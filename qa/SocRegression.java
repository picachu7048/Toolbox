import com.example.asciibinaryapp.SocEngine;
import com.example.asciibinaryapp.SocEngine.Result;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Runs against the production Java source, with no Android mocks or testing libraries. */
public final class SocRegression {
    static int passed, failed;
    static final String T = "2026-01-01T01:";
    static final String F = T+"00:00Z action=DENY src=192.0.2.15 dst=10.1.2.3 dpt=22 proto=TCP user=alex status=failed attempts=7";
    static final String S = T+"01:00Z action=ALLOW src=192.0.2.15 dst=10.1.2.3 dpt=22 proto=TCP user=alex status=success";
    static final String B = T+"02:00Z action=ALLOW src=10.1.2.3 dst=203.0.113.2 dpt=443 proto=TCP bytes_out=10485760";
    static final String I = T+"02:10Z action=BLOCK src=10.1.2.3 dst=203.0.113.2 dpt=443 proto=TCP rule=IPS-AUTO";
    static final String CHAIN = F+"\n"+S+"\n"+B;
    static boolean has(Result r,String phrase) { return r.signals.stream().anyMatch(s->s.title.contains(phrase)); }
    static void test(String name, String input, Predicate<Result> assertion) {
        try {
            Result r=SocEngine.inspect(input);
            if (!assertion.test(r)) throw new AssertionError(r.severity + " " +
                r.signals.stream().map(s->s.title).collect(Collectors.joining(", ")));
            passed++;
            System.out.println("PASS  "+name);
        } catch (Throwable e) { failed++; System.err.println("FAIL  "+name+" "+e); }
    }
    static void reject(String name, String data) {
        try { SocEngine.inspect(data); failed++; System.err.println("FAIL  "+name); }
        catch (IllegalArgumentException e) { passed++; System.out.println("PASS  "+name); }
    }
    static void noChain(String name,String sample) { test(name,sample,r->!has(r,"Suspected compromise")); }
    static void critical(String name,String sample) { test(name,sample,r->"Critical".equals(r.severity)&&r.firewallFailures>=5&&r.firewallSuccesses==1); }
    static String scan(String p){return T+"01:30Z src=192.0.2.5 dst=10.0.0.1 action=DENY dpt="+p;}
    public static void main(String[] args) throws Exception {
        if (args.length>0) {
            String log=Files.readString(Paths.get(args[0]));
            test("Firewall fixture, counts and source lines",log,r->r.firewallFailures==25 && r.firewallSuccesses==1 &&
                r.recognized.size()==8 && r.outboundBytes==52428800L && r.logins.get(1).before==25 &&
                r.signals.get(0).lines.equals(Arrays.asList(6,7)) && "Critical".equals(r.severity) &&
                has(r,"IPS intervention") && has(r,"Port scanning") && has(r,"Repeated SSH") && has(r,"Successful login"));
        }
        critical("Independent fixture",CHAIN);
        critical("Out of order records",B+"\n"+S+"\n"+F);
        critical("CRLF",CHAIN.replace("\n","\r\n"));
        critical("CR only",CHAIN.replace("\n","\r"));
        critical("UTF8 BOM","\ufeff"+CHAIN);
        critical("Five minute login boundary",CHAIN.replace("01:00:00Z","00:56:00Z"));
        critical("Five minute transfer boundary",CHAIN.replace("01:02:00Z","01:06:00Z"));
        critical("Failure count threshold",CHAIN.replace("attempts=7","attempts=5"));
        critical("Timezone normalization",CHAIN.replace("01:00:00Z","06:30:00+05:30"));
        critical("Fractional timestamps",CHAIN.replace("00Z","00.123Z"));
        critical("Lowercase actions",CHAIN.toLowerCase(Locale.ROOT).replace("t01:","T01:").replace("z ","Z "));
        critical("Alias fields",CHAIN.replace("src=","src_ip=").replace("dst=","dst_ip=").replace("dpt=","dst_port=").replace("bytes_out","bytes_sent"));
        critical("Nonstandard SSH port with explicit service",CHAIN.replace("dpt=22","dpt=2222 service=ssh"));
        critical("Repeated failures instead of aggregate",(F.replace(" attempts=7","")+"\n").repeat(5)+S+"\n"+B);
        noChain("Different user",F+"\n"+S.replace("alex","guest")+"\n"+B);
        noChain("Different login source",F+"\n"+S.replace(".15 ",".16 ")+"\n"+B);
        noChain("Different login target",F+"\n"+S.replace(".3 ",".4 ")+"\n"+B);
        noChain("Different egress source",F+"\n"+S+"\n"+B.replace(".3 ",".4 "));
        noChain("Different login port",F+"\n"+S.replace("dpt=22","dpt=2222 service=ssh")+"\n"+B);
        noChain("Missing user",CHAIN.replace(" user=alex",""));
        noChain("Placeholder account",CHAIN.replace("alex","unknown"));
        noChain("SSH over wrong protocol",CHAIN.replace("TCP","UDP"));
        noChain("Plain ALLOW",CHAIN.replace("status=success",""));
        noChain("No confirmed login",CHAIN.replace("status=success","msg=\"no login success\""));
        noChain("Inbound only",F+"\n"+S);
        noChain("No login",F+"\n"+B);
        noChain("No failures",S+"\n"+B);
        noChain("Insufficient failures",CHAIN.replace("attempts=7","attempts=4"));
        noChain("Too few outbound bytes",CHAIN.replace("10485760","10485759"));
        noChain("Late login",CHAIN.replace("01:00:00Z","00:55:59Z"));
        noChain("Late transfer",CHAIN.replace("01:02:00Z","01:06:01Z"));
        noChain("Transfer predates login",CHAIN.replace("01:02:00Z","00:59:29Z"));
        noChain("Invalid month",CHAIN.replace("2026-01-01","2026-13-01"));
        noChain("Missing offset",CHAIN.replace("Z "," "));
        noChain("Missing times",CHAIN.replaceAll("2026-01-01T[^ ]* ",""));
        noChain("Denied transfer",F+"\n"+S+"\n"+B.replace("ALLOW","DENY"));
        noChain("Success reset",F+"\n"+S+"\n"+S.replace("01:01:00","01:05:00")+"\n"+B.replace("01:02:00","01:06:01"));
        for(String dst: List.of("10.3.1.5","172.16.1.1","172.31.1.2","192.168.0.1","127.0.0.1","0.0.0.0","169.254.1.3","100.64.0.1","100.127.7.2","224.0.0.1","255.255.255.255"))
            test("Excluded destination "+dst,B.replace("203.0.113.2",dst),r->r.outboundBytes==0);
        for(String addr:List.of("10.5.4.3","172.16.0.7","172.31.255.20","192.168.2.3"))
            test("Private source "+addr,B.replace("10.1.2.3",addr),r->r.outboundBytes==10485760L);
        for(String addr:List.of("172.15.255.255","172.32.0.1","192.167.0.2","192.169.1.3","203.0.113.2"))
            test("Nonprivate source "+addr,B.replace("10.1.2.3",addr),r->r.outboundBytes==0);
        for (String x :List.of("0","-3","junk","1.0","100001","9223372036854775808","1e4"))
            test("Reject invalid attempts "+x,F.replace("attempts=7","attempts="+x),r->r.firewallFailures==0&&r.recognized.isEmpty());
        for (String x :List.of("-1","NaN","10485760.5","1e9","9223372036854775808"))
            test("Reject invalid byte count "+x,B.replace("10485760",x),r->r.outboundBytes==0&&r.recognized.isEmpty());
        for (String invalid:List.of("256.0.0.1","-1.1.1.1","10.0.0","10.000.3.3","10.1.1.1.1","::1"))
            test("Invalid or unsupported source "+invalid,F.replace("192.0.2.15",invalid),r->r.recognized.isEmpty());
        for (String port:List.of("65536","-1","0","test"))
            test("Invalid port "+port,scan(port),r->r.recognized.isEmpty());
        test("Scan 3 ports",scan("1")+"\n"+scan("80")+"\n"+scan("65535"),r->has(r,"Port scanning"));
        test("Same port repeated",(scan("80")+"\n").repeat(9),r->!has(r,"Port scanning"));
        test("Two ports",scan("1")+"\n"+scan("2"),r->!has(r,"Port scanning"));
        test("Different targets",scan("1")+"\n"+scan("2")+"\n"+scan("3").replace("10.0.0.1","10.0.0.4"),r->!has(r,"Port scanning"));
        test("Scan outside window",scan("1")+"\n"+scan("2")+"\n"+scan("3").replace("01:30","06:31"),r->!has(r,"Port scanning"));
        test("Unrelated IPS block",I,r->has(r,"IPS block")&&!has(r,"intervention"));
        test("IPS matching flow",B+"\n"+I,r->has(r,"IPS intervention"));
        test("IPS wrong target",B+"\n"+I.replace(".2 ",".6 "),r->!has(r,"intervention"));
        test("IPS wrong protocol",B+"\n"+I.replace("TCP","UDP"),r->!has(r,"intervention"));
        test("IPS wrong port",B+"\n"+I.replace("443","444"),r->!has(r,"intervention"));
        test("No automatic compromise from transfer",B,r->r.severity.equals("Medium"));
        test("Repeated volume sum",B+"\n"+B,r->r.outboundBytes==20971520);
        String spray="";
        for(int i=0;i<5;i++)spray+=F.replace("alex","demo"+i).replace("attempts=7","attempts=1")+"\n";
        test("Spray five accounts",spray,r->has(r,"spraying"));
        test("Spray below five distinct users",spray.replace("demo4","demo1"),r->!has(r,"spraying"));
        for (String id:List.of("1102","4719","4720","4728","4732","7045","4698","1116","1117")){
            test("Windows event "+id,"EventID="+id,r->r.signals.size()==1&&r.recognized.size()==1);
            test("Unrelated provider "+id,"EventID="+id+" provider=unrelated",r->r.signals.isEmpty()&&r.recognized.isEmpty());
        }
        test("Unrecognized log","backup successful",r->r.recognized.isEmpty());
        test("Unsupported event ID","EventID=333",r->r.recognized.isEmpty());
        test("HTTP normal","method=GET path=/hello status=200",r->r.signals.isEmpty() && r.recognized.size()==1);
        test("HTTP access log","192.0.2.5 - - [01/Jan/2026:00:00:00 +0000] \"GET /index.html HTTP/1.1\" 200 42",r->r.recognized.size()==1);
        test("HTTP directory pattern","method=GET path=/../example status=403",r->has(r,"traversal"));
        test("HTTP script marker","method=GET path=/%3Cscript%3E status=400",r->has(r,"Script"));
        test("HTTP query marker","method=GET path=/search?q=union%20select status=403",r->has(r,"SQL"));
        test("HTTP malformed escape","method=GET path=/%ZZ status=404",r->r.signals.isEmpty());
        test("CSV headers and quoted value","src,dst,action,dpt,bytes_out,msg\n10.1.2.3,203.0.113.2,ALLOW,443,10485760,\"A, B\"",r->r.outboundBytes==10485760&&r.recognized.contains(2));
        test("CSV malformed quote","method,path,status\nGET,\"/hello,200",r->r.recognized.isEmpty());
        test("Flat JSON","{\"action\":\"DENY\",\"src\":\"192.0.2.7\",\"dst\":\"10.0.0.7\",\"dpt\":22,\"attempts\":25,\"status\":\"failed\"}",r->r.firewallFailures==25);
        test("Unclosed JSON","{\"eventid\":1102",r->r.recognized.isEmpty());
        test("Conflicting duplicate action",B+" action=DENY",r->r.recognized.isEmpty());
        test("Critical survives display limit","EventID=4720\n".repeat(105)+CHAIN,r->r.signals.size()==100&&r.omitted>0&&r.severity.equals("Critical"));
        test("Maximum input length","x".repeat(65536),r->r.recognized.isEmpty());
        reject("Oversized input","x".repeat(65537));reject("Blank input"," \t\n");reject("Null input",null);
        System.out.println("Passed "+passed+" / "+(passed+failed));
        if(failed!=0) System.exit(1);
    }
}

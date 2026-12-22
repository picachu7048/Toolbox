package com.example.asciibinaryapp;

import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.text.ParsePosition;
import java.util.*;
import java.util.regex.*;

/** Offline, bounded, evidence-based triage. No external lookups or active network requests. */
public final class SocEngine {
    private SocEngine() {}
    private static final int WINDOW = 300;
    private static final long LARGE_TRANSFER = 10L * 1024 * 1024;
    private static final Pattern FIELD = Pattern.compile(
        "(?i)(?:^|[\\s,{])[\"']?(@?[a-z][a-z0-9_-]*)[\"']?\\s*[:=]\\s*(?:\"([^\"\\r\\n]*)\"|'([^'\\r\\n]*)'|([^\\s,}]+))");
    private static final Pattern ISO = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?(?:Z|[+-]\\d{2}:\\d{2})");
    private static final Pattern HTTP = Pattern.compile("^([0-9.]+)\\s+\\S+\\s+\\S+\\s+\\[[^\\]]+\\]\\s+\"(?:GET|POST|PUT|DELETE|HEAD|OPTIONS|PATCH)\\s+([^\\s\"]+)\\s+HTTP/[0-9.]+\"\\s+(\\d{3})(?:\\s|$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SQL = Pattern.compile("(?i)\\bunion\\s+(?:all\\s+)?select\\b|['\"]\\s*or\\s+['\"]?\\d+\\s*=\\s*['\"]?\\d+");
    private static final Pattern XSS = Pattern.compile("(?i)<\\s*script\\b|<[^<>]{1,512}\\bon(?:error|load)\\s*=");
    private static final Pattern TRAVERSAL = Pattern.compile("(?:^|[/\\\\=])\\.\\.[/\\\\]");
    public static final class Signal {
        public final String title, severity, confidence, mapping, explanation, action;
        public final List<Integer> lines;
        Signal(String title, String severity, String confidence, String mapping, String explanation, String action, List<Integer> lines) {
            this.title=title; this.severity=severity; this.confidence=confidence; this.mapping=mapping;
            this.explanation=explanation; this.action=action;
            this.lines=Collections.unmodifiableList(new ArrayList<>(lines));
        }
    }
    /** A firewall login count keeps its original evidence line, even after chronological sorting. */
    public static final class Login {
        public final int line, before, after;
        public final String source, destination, user, time;
        public final boolean success, aggregate;
        Login(Event e, int before, int after) {
            this.line = e.line;
            source = e.src;
            destination = e.dst;
            user = e.user;
            time = e.stamp;
            this.before = before;
            this.after = after;
            success = e.auth < 0;
            aggregate = e.auth > 1;
        }
    }
    public static final class Result {
        public final List<Login> logins;
        public final Set<Integer> structured;
        public final int missingTimes;
        public final int omitted;
        public final List<Signal> signals;
        public final Set<Integer> recognized;
        public final String severity;
        public final long outboundBytes;
        public final int firewallFailures, firewallSuccesses;
        Result(List<Signal> signals, Set<Integer> recognized, long outboundBytes, int failures, int successes,
               List<Login> logins, Set<Integer> structured, int missingTimes) {
            this.logins = Collections.unmodifiableList(logins);
            this.structured = Collections.unmodifiableSet(structured);
            this.missingTimes = missingTimes;
            this.omitted = Math.max(0, signals.size() - 100);
            if (omitted > 0) signals = signals.subList(0,100);
            this.signals=Collections.unmodifiableList(new ArrayList<>(signals));
            this.recognized=Collections.unmodifiableSet(new LinkedHashSet<>(recognized));
            this.outboundBytes=outboundBytes; this.firewallFailures=failures; this.firewallSuccesses=successes;
            String level="Unknown";
            for(Signal signal:signals) if(rank(signal.severity)>rank(level)) level=signal.severity;
            this.severity=level;
        }
    }
    private static final class Event {
        final int line; final Map<String,String> fields; final long time;
        final String src,dst,user,action,rule,msg,stamp,protocol; final int port,auth;
        Event(int i, String raw, Map<String,String> values) {
            line = i;
            fields = values;
            Matcher match = ISO.matcher(raw);
            stamp = match.find() ? match.group() : first(fields,"timestamp","time","@timestamp");
            time = time(stamp);
            src=ip(first(fields,"src","src_ip","source_ip","source","ipaddress"));
            dst=ip(first(fields,"dst","dst_ip","dest_ip","destination_ip"));
            String account = first(fields,"user","username","targetusername");
            user = account.matches("(?i)-|unknown|null|n/a") ? "" : account;
            protocol = first(fields,"proto","protocol").toUpperCase(Locale.ROOT);
            action=first(fields,"action").toUpperCase(Locale.ROOT);
            rule=first(fields,"rule"); msg=first(fields,"msg","message").toLowerCase(Locale.ROOT);
            port=(int)number(first(fields,"dpt","dst_port","dest_port","dport"),65535);
            auth = authentication(this);
        }
        boolean firewall(){return !src.isEmpty()&&!dst.isEmpty()&&port>0&&Arrays.asList("ALLOW","DENY","DROP","BLOCK","REJECT").contains(action);}
        boolean allowed(){return "ALLOW".equals(action);}
        boolean denied(){return Arrays.asList("DENY","DROP","BLOCK","REJECT").contains(action);}
        String hostKey(){return src+"|"+dst;}
        String authKey(){return hostKey()+"|"+port+"|"+user;}
    }
    // One physical record per row. Quoted CSV cells can contain commas and doubled quotes.
    private static List<String> cells(String row) {
        List<String> columns = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < row.length(); i++) {
            char c = row.charAt(i);
            if (quoted && c == '"') {
                if (i + 1 < row.length() && row.charAt(i + 1) == '"') {
                    cell.append(c);
                    i++;
                } else {
                    quoted = false;
                    closed = true;
                }
            } else if (!quoted && c == ',') {
                columns.add(cell.toString().trim());
                cell.setLength(0);
                closed = false;
            } else if (!quoted && c == '"' && cell.length() == 0 && !closed) {
                quoted = true;
            } else if (closed || (!quoted && c == '"')) {
                return Collections.emptyList();
            } else {
                cell.append(c);
            }
        }
        if (quoted) return Collections.emptyList();
        columns.add(cell.toString().trim());
        return columns;
    }

    private static List<String> header(String line) {
        List<String> columns = cells(line.toLowerCase(Locale.ROOT));
        if (columns.size() < 2 || new HashSet<>(columns).size() != columns.size()) return null;
        for (String key : columns) if (!key.matches("@?[a-z][a-z0-9_-]{0,48}")) return null;
        if (columns.contains("action") && (columns.contains("dpt") || columns.contains("dst_port") ||
            columns.contains("dport") || columns.contains("dest_port"))) return columns;
        if (columns.contains("method") && (columns.contains("path") || columns.contains("uri"))) return columns;
        return null;
    }

    private static Map<String,String> fields(String line){
        Map<String,String> result=new LinkedHashMap<>(); Matcher m=FIELD.matcher(line);
        while(m.find()) {
            String v=m.group(2)!=null?m.group(2):m.group(3)!=null?m.group(3):m.group(4);
            String k=m.group(1).toLowerCase(Locale.ROOT);
            if(result.containsKey(k)&&!result.get(k).equals(v)) return Collections.emptyMap();
            result.put(k,v);
        }
        return result;
    }
    private static String first(Map<String,String> m,String... keys){for(String k:keys){String v=m.get(k);if(v!=null)return v;}return "";}
    private static String ip(String value){
        String[] p=value.split("\\.",-1); if(p.length!=4)return "";
        for(String n:p) if(!n.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(n)>255)return "";
        return value;
    }
    private static long number(String s,long max){
        if(!s.matches("[0-9]{1,19}"))return 0;
        try{long n=Long.parseLong(s);return n<=max?n:0;}catch(NumberFormatException e){return 0;}
    }
    private static boolean internal(String ip){
        if(ip.isEmpty())return false;
        String[] p=ip.split("\\."); int a=Integer.parseInt(p[0]),b=Integer.parseInt(p[1]);
        return a==10||a==172&&b>=16&&b<=31||a==192&&b==168;
    }
    private static boolean external(String value) {
        if (value.isEmpty() || internal(value)) return false;
        String[] parts = value.split("\\.");
        int first = Integer.parseInt(parts[0]), second = Integer.parseInt(parts[1]);
        return first > 0 && first != 127 && first < 224 &&
            !(first == 169 && second == 254) && !(first == 100 && second >= 64 && second <= 127);
    }
    private static long time(String raw){
        Matcher m=ISO.matcher(raw); if(!m.matches())return -1;
        String value=m.group().replaceFirst("\\.\\d+(?=Z|[+-])","");
        if(value.endsWith("Z")) value=value.substring(0,value.length()-1)+"+00:00";
        value=value.substring(0,value.length()-3)+value.substring(value.length()-2);
        SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ",Locale.ROOT);
        f.setLenient(false); ParsePosition p=new ParsePosition(0); Date d=f.parse(value,p);
        return d!=null&&p.getIndex()==value.length()?d.getTime()/1000:-1;
    }
    // Only correlate events with valid explicit timestamps; don't silently join unrelated untimed records.
    private static boolean within(Event a,Event b){return a.time>=0&&b.time>=a.time&&b.time-a.time<=WINDOW;}
    private static int authentication(Event e){
        if(!e.firewall() || (!e.protocol.isEmpty() && !e.protocol.equals("TCP"))) return 0;
        boolean auth=e.port==22||"ssh".equalsIgnoreCase(first(e.fields,"service"));
        if(!auth)return 0;
        if(e.denied()&&(e.msg.contains("brute force detected")||e.msg.contains("login failed")||e.msg.contains("authentication fail")||"failed".equalsIgnoreCase(first(e.fields,"status")))){
            long attempts=number(first(e.fields,"attempts"),100000);
            return e.fields.containsKey("attempts") ? (int) attempts : 1;
        }
        if(e.allowed() && !e.msg.matches(".*\\b(no|not|without|unsuccessful|denied|failed)\\b.*") &&
            (e.msg.contains("login success") || e.msg.contains("accepted password") ||
            "success".equalsIgnoreCase(first(e.fields,"status")))) return -1;
        return 0;
    }
    public static int rank(String value){
        switch(value){case "Critical":return 4;case "High":return 3;case "Medium":return 2;case "Low":return 1;default:return 0;}
    }
    private static List<Integer> lines(Event... events){List<Integer> out=new ArrayList<>();for(Event e:events)out.add(e.line);return out;}
    private static void add(List<Signal> out,Set<String> seen,String key,String title,String severity,String confidence,String mapping,String detail,String action,List<Integer> evidence){
        if(seen.add(key))out.add(new Signal(title,severity,confidence,mapping,detail,action,evidence));
    }
    private static List<Event> group(Map<String,List<Event>> groups,String key,Event e){
        List<Event> list=groups.get(key);if(list==null){list=new ArrayList<>();groups.put(key,list);}
        for(Iterator<Event> it=list.iterator();it.hasNext();)if(!within(it.next(),e))it.remove();
        list.add(e);return list;
    }
    private static List<Integer> evidence(List<Event> events){
        List<Integer> out=new ArrayList<>();for(Event e:events){if(out.size()==30)break;out.add(e.line);}return out;
    }
    public static Result inspect(String raw){
        if(raw==null||raw.trim().isEmpty()||raw.length()>65536)throw new IllegalArgumentException("Enter up to 65,536 characters.");
        List<Signal> out=new ArrayList<>();Set<String> seen=new HashSet<>();Set<Integer> recognized=new LinkedHashSet<>();
        Map<String,List<Event>> scans=new HashMap<>(), logins=new HashMap<>(), sprays=new HashMap<>();
        Map<String,Event> suspiciousAccess=new HashMap<>(), largeEgress=new HashMap<>();
        List<Event> records=new ArrayList<>();String[] rawLines=raw.split("\\r\\n|\\r|\\n",-1);
        List<Login> trace = new ArrayList<>();
        Set<Integer> structured = new HashSet<>();
        int missingTimes = 0;
        List<String> columns = null;
        boolean firstRow = true;
        int failures=0,successes=0;long outbound=0;
        for(int i=0;i<rawLines.length;i++){
            String line = rawLines[i].trim();
            if (line.isEmpty()) continue;
            if (line.charAt(0) == '\uFEFF') line = line.substring(1);
            if (firstRow) {
                firstRow = false;
                if (line.indexOf(',') >= 0) columns = header(line);
                if (columns != null) {
                    structured.add(i+1);
                    continue;
                }
            }
            Map<String,String> values;
            if (columns != null) {
                structured.add(i+1);
                List<String> row = cells(line);
                if (row.size() != columns.size()) continue;
                values = new LinkedHashMap<>();
                for (int c=0; c<columns.size(); c++) {
                    if (!row.get(c).isEmpty()) values.put(columns.get(c), row.get(c));
                }
            } else {
                if (line.startsWith("{") && !line.endsWith("}")) {
                    structured.add(i+1);
                    continue;
                }
                values = fields(line);
            }
            Event e = new Event(i+1,line,values);
            boolean fw = e.firewall();
            if (fw) {
                structured.add(e.line);
                if (e.fields.containsKey("attempts") && number(e.fields.get("attempts"),100000) == 0) continue;
                String size = first(e.fields,"bytes_out","out_bytes","bytes_sent");
                if (!size.isEmpty() && !size.equals("0") && number(size,Long.MAX_VALUE) == 0) continue;
                recognized.add(e.line);
                records.add(e);
                if (e.time < 0) missingTimes++;
                continue;
            }
            if ((e.fields.containsKey("dpt") || e.fields.containsKey("dst_port") ||
                e.fields.containsKey("dest_port") || e.fields.containsKey("dport")) && !e.action.equals("LOGIN")) {
                structured.add(e.line);
                continue;
            }
            String id=first(e.fields,"eventid","event_id","eventcode");
            String provider=first(e.fields,"provider","providername","source_name").toLowerCase(Locale.ROOT);
            if (!provider.isEmpty() && !id.isEmpty()) {
                boolean accepted = id.equals("1116") || id.equals("1117") ? provider.contains("defender")
                    : id.equals("7045") ? provider.contains("service control manager")
                    : provider.contains("security-auditing") || provider.equals("security") ||
                      (id.equals("1102") && provider.contains("eventlog"));
                if (!accepted) {
                    structured.add(e.line);
                    continue;
                }
            }
            if(Arrays.asList("4624","4625","1102","4720","4728","4732","7045","4698","1116","1117","4719").contains(id)){
                recognized.add(e.line);
                String title=null,mapping=null,detail=null,action=null;
                switch(id){
                    case "1102":title="Audit log cleared";mapping="T1070.001";detail="Windows Security log-clear event.";action="Confirm authorized maintenance and preserve remaining logs.";break;
                    case "4719":title="Audit policy changed";mapping="T1562.002";detail="Windows audit policy change event.";action="Review change ticket and audit settings.";break;
                    case "4720":title="Account created";mapping="T1136";detail="Windows account creation event.";action="Validate account owner and authorization.";break;
                    case "4728":case "4732":title="Group membership changed";mapping="T1098";detail="Account added to a Windows security group; privilege depends on group.";action="Review group privileges and approval.";break;
                    case "7045":title="Service installed";mapping="T1543.003";detail="Windows service installation event.";action="Verify service binary, signer and change ticket.";break;
                    case "4698":title="Scheduled task created";mapping="T1053.005";detail="Windows scheduled task creation event.";action="Inspect task owner, command and approved changes.";break;
                    case "1116":title="Antimalware detection reported";mapping="";detail="Defender detection event; validate provider and threat.";action="Review Defender evidence and containment.";break;
                    case "1117":title="Antimalware action reported";mapping="";detail="Defender action event; outcome needs verification.";action="Verify action result and endpoint health.";break;
                }
                if (title != null) structured.add(e.line);
                if(title!=null)add(out,seen,"win:"+id+":"+e.line,title,id.equals("1102")||id.equals("1116")?"High":"Medium","Review required",mapping,detail,action,lines(e));
            }
            Matcher http=HTTP.matcher(line);
            String request="";
            if(http.find()&&!ip(http.group(1)).isEmpty()){recognized.add(e.line); structured.add(e.line); request=http.group(2);}
            else if(first(e.fields,"method").matches("(?i)GET|POST|HEAD|PUT|PATCH|OPTIONS|DELETE")&&!first(e.fields,"path","uri","request_uri").isEmpty()&&
                    first(e.fields,"status","status_code").matches("[1-5][0-9]{2}")){
                recognized.add(e.line); structured.add(e.line); request=first(e.fields,"path","uri","request_uri");
            }
            if(!request.isEmpty()){
                String decoded=request;try{decoded=URLDecoder.decode(request,"UTF-8");}catch(Exception ignored){}
                String[] names={"SQL injection pattern","Script injection pattern","Path traversal pattern"};
                Pattern[] patterns={SQL,XSS,TRAVERSAL};String[] maps={"T1190","T1190","T1190"};
                for(int j=0;j<patterns.length;j++)if(patterns[j].matcher(decoded).find())
                    add(out,seen,"web:"+j,names[j],"Medium","Suspected",maps[j],"Suspicious request target; response status does not prove exploitation.","Review web application and WAF logs; validate whether the request succeeded.",lines(e));
            }
        }
        // Sort timestamped firewall events; keep original physical source line references.
        Collections.sort(records,new Comparator<Event>(){public int compare(Event a,Event b){int c=Long.compare(a.time,b.time);return c!=0?c:Integer.compare(a.line,b.line);}});
        for(Event e:records){
            if(e.denied()){
                List<Event> g=group(scans,e.hostKey(),e);
                Map<Integer,Integer> ports=new LinkedHashMap<>();
                for(Event p:g) ports.put(p.port,p.line);
                if(ports.size()>=3)add(out,seen,"scan:"+e.hostKey(),"Port scanning suspected","Medium","Suspected","T1595",
                   "At least three distinct denied destination ports from one source to one host in five minutes.","Review source baseline and firewall telemetry.",new ArrayList<>(ports.values()));
            }
            if (e.auth > 0) {
                failures += e.auth;
                List<Event> group = group(logins, e.authKey(), e);
                int count = 0;
                for (Event previous : group) count += previous.auth;
                trace.add(new Login(e, count - e.auth, count));
                if (count >= 5) add(out, seen, "brute:" + e.authKey(),
                    "Repeated SSH authentication failures", "High", "Suspected brute force", "T1110",
                    "At least five failures are recorded. Aggregate counts depend on the logging source.",
                    "Validate individual failures against server logs and check for retries.", evidence(group));
                if (!e.user.isEmpty()) {
                    List<Event> attempts = group(sprays, e.hostKey() + "|" + e.port, e);
                    Map<String, Integer> accounts = new LinkedHashMap<>();
                    for (Event p : attempts) accounts.put(p.user, p.line);
                    if (accounts.size() >= 5) add(out, seen, "spray:" + e.hostKey(),
                        "Password spraying suspected", "Medium", "Suspected", "T1110.003",
                        "One source targeted at least five accounts in five minutes. Password reuse is unknown.",
                        "Check shared gateways and account lockouts.", new ArrayList<>(accounts.values()));
                }
            } else if (e.auth == -1) {
                successes++;
                List<Event> group = logins.remove(e.authKey());
                int count = 0;
                List<Integer> ids = new ArrayList<>();
                if (group != null && !e.user.isEmpty()) {
                    for (Event p : group) if (within(p, e)) {
                        count += p.auth;
                        if (ids.size() < 5) ids.add(p.line);
                    }
                }
                trace.add(new Login(e, count, 0));
                if (count >= 5) {
                    ids.add(e.line);
                    suspiciousAccess.put(e.dst,e);
                    add(out,seen,"access:"+e.authKey(),"Successful login after failures","High","Suspected","T1078",
                        "Reported authentication success after repeated failures for the same source, host, port and account.",
                        "Confirm the SSH login against server authentication records and inspect active sessions.",ids);
                }
            }
            long bytes=number(first(e.fields,"bytes_out","out_bytes","bytes_sent"),Long.MAX_VALUE);
            if(e.allowed()&&internal(e.src)&&external(e.dst)&&bytes>=LARGE_TRANSFER){
                outbound=outbound>Long.MAX_VALUE-bytes?Long.MAX_VALUE:outbound+bytes;
                largeEgress.put(e.hostKey()+"|"+e.port+"|"+e.protocol,e);
                add(out,seen,"egress:"+e.hostKey()+"|"+e.port+"|"+e.protocol,"Large outbound transfer","Medium","Suspected","TA0010",
                    "At least 10 MiB sent in one allowed outbound record. The content and authorization are unknown.","Check flow, endpoint and DLP evidence; expected backups can be benign.",lines(e));
                Event access=suspiciousAccess.get(e.src);
                if(access!=null&&within(access,e))add(out,seen,"chain:"+e.src,"Suspected compromise with outbound transfer","Critical","Suspected","T1078 / TA0010",
                    "Reported SSH success after repeated failures, followed by a large outbound transfer from the same host within five minutes.","Escalate to incident response; verify login, preserve evidence, assess isolation and investigate transferred content.",lines(access,e));
            }
            if(e.denied()&&("IPS-AUTO".equalsIgnoreCase(e.rule)||e.msg.contains("ips") && e.msg.contains("connection terminated"))){
                Event flow=largeEgress.get(e.hostKey()+"|"+e.port+"|"+e.protocol);
                if(flow!=null&&within(flow,e))add(out,seen,"ips:"+e.hostKey()+"|"+e.port+"|"+e.protocol,"IPS intervention recorded","Medium","Observed","",
                    "A blocked event matches the preceding large outbound flow by endpoints and port. Full containment is unknown.","Confirm the block and check for other active sessions.",lines(flow,e));
                else add(out,seen,"ips-only:"+e.hostKey(),"IPS block recorded","Low","Observed","","Firewall/IPS block reported; preceding flow not established.","Review the original IPS alert.",lines(e));
            }
        }
        Collections.sort(out,new Comparator<Signal>(){public int compare(Signal a,Signal b){return Integer.compare(rank(b.severity),rank(a.severity));}});
        return new Result(out,recognized,outbound,failures,successes,trace,structured,missingTimes);
    }
}

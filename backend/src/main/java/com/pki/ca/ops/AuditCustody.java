package com.pki.ca.ops;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.time.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Offline custodian writes. Application reads. The database floor is only a second consistency check. */
public final class AuditCustody {
    private final JdbcTemplate db;
    private final Path directory;
    private final String system;
    private final SecretKeySpec key;
    private final long minimum;
    private final Duration maxAge;

    public AuditCustody(JdbcTemplate db,Path directory,String system,byte[] secret,long minimum,Duration maxAge) {
        if(!system.matches("[A-Za-z0-9_-]{1,48}") || secret.length<32 || minimum<1 || maxAge.isNegative() || maxAge.isZero()
                || !directory.isAbsolute() || !Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS))
            throw new IllegalArgumentException("Invalid custody configuration");
        this.db=db;
        this.directory=directory;
        this.system=system;
        this.minimum=minimum;
        this.maxAge=maxAge;
        this.key=new SecretKeySpec(secret,"HmacSHA256");
    }

    public record Evidence(long sequence,long position,long pending,Instant time,String digest) {}

    private String mac(byte[] input) throws Exception {
        var mac=Mac.getInstance("HmacSHA256");
        mac.init(key);
        return HexFormat.of().formatHex(mac.doFinal(input));
    }

    private Path path(long sequence) {
        return directory.resolve(system+"-"+sequence+".seal");
    }

    private long latest() throws IOException {
        long high=0;
        try(var entries=Files.newDirectoryStream(directory,system+"-*.seal")) {
            for(Path file:entries) {
                String name=file.getFileName().toString();
                long seq=Long.parseLong(name.substring(system.length()+1,name.length()-5));
                require(seq>0 && path(seq).equals(file));
                high=Math.max(high,seq);
            }
        }
        return high;
    }

    private static void require(boolean ok) {
        if(!ok) throw new IllegalStateException("Audit custody verification failed");
    }

    private static boolean same(String a,String b) {
        return MessageDigest.isEqual(a.getBytes(UTF_8),b.getBytes(UTF_8));
    }

    private String history(long end) throws Exception {
        var chain=Mac.getInstance("HmacSHA256");
        chain.init(key);
        chain.update(("audit-v1/"+system).getBytes(UTF_8));
        return db.query("select * from audit_events where id<=? order by id",rs->{
            byte[] previous=chain.doFinal();
            long last=0;
            int count=rs.getMetaData().getColumnCount();
            while(rs.next()) {
                last=rs.getLong(1);
                chain.update(previous);
                for(int i=1;i<=count;i++) {
                    byte[] value=rs.getBytes(i);
                    chain.update(java.nio.ByteBuffer.allocate(4).putInt(value==null?-1:value.length).array());
                    if(value!=null) chain.update(value);
                }
                previous=chain.doFinal();
            }
            require(last==end);
            return HexFormat.of().formatHex(previous);
        },end);
    }

    public Evidence verify() throws Exception { return read(true); }

    private Evidence read(boolean fresh) throws Exception {
        long high=latest();
        long floor=db.queryForObject("select required_seq from ops_custody where id=1",Long.class);
        require(high>=minimum && high>=floor);
        String previous="GENESIS",digest="";
        long position=0;
        Instant time=Instant.EPOCH;
        for(long n=1;n<=high;n++) {
            Path file=path(n);
            require(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) && Files.size(file)<=512);
            String raw=Files.readString(file,UTF_8);
            String[] f=raw.split("[|]",-1);
            require(f.length==8 && f[0].equals("v1") && f[1].equals(system) && Long.parseLong(f[2])==n
                && f[6].equals(previous) && same(f[7],mac(raw.substring(0,raw.lastIndexOf('|')).getBytes(UTF_8))));
            long next=Long.parseLong(f[3]);
            var stamp=Instant.parse(f[4]);
            require(next>=position && !stamp.isBefore(time) && !stamp.isAfter(Instant.now()));
            position=next;
            time=stamp;
            digest=f[5];
            previous=f[7];
        }
        require(!fresh || time.plus(maxAge).isAfter(Instant.now()));
        require(same(digest,history(position)));
        require(position>=db.queryForObject("select sealed_position from ops_custody where id=1",Long.class));
        return new Evidence(high,position,db.queryForObject("select count(*) from audit_events where id>?",Long.class,position),time,digest);
    }

    /** Run quiesced, with the external register's exact previous sequence. No automatic initialization. */
    public Evidence seal(long expected) throws Exception {
        require(latest()==expected);
        String previous="GENESIS";
        if(expected==0) {
            require(minimum==1 && db.queryForObject("select required_seq from ops_custody where id=1",Long.class)==0);
        } else {
            require(read(false).sequence()==expected);
            previous=Files.readString(path(expected)).split("[|]")[7];
        }
        long end=db.queryForObject("select coalesce(max(id),0) from audit_events",Long.class);
        String content="v1|"+system+"|"+(expected+1)+"|"+end+"|"+Instant.now()+"|"+history(end)+"|"+previous;
        Files.writeString(path(expected+1),content+"|"+mac(content.getBytes(UTF_8)),UTF_8,StandardOpenOption.CREATE_NEW);
        var result=verify();
        require(db.update("update ops_custody set required_seq=?,sealed_position=? where id=1 and required_seq<=?",
            result.sequence(),end,expected)==1);
        return result;
    }

    public static AuditCustody from(JdbcTemplate db,java.util.function.Function<String,String> config) throws Exception {
        Path root=Path.of(config.apply("PKI_AUDIT_DIR"));
        Path file=Path.of(config.apply("PKI_AUDIT_KEY_FILE"));
        require(file.isAbsolute() && Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)
            && Files.size(file)==32 && !file.toRealPath().startsWith(root.toRealPath()));
        return new AuditCustody(db,root,config.apply("PKI_SYSTEM_ID"),Files.readAllBytes(file),
            Long.parseLong(config.apply("PKI_AUDIT_MIN_SEQUENCE")),Duration.ofSeconds(
            Long.parseLong(Objects.requireNonNullElse(config.apply("PKI_AUDIT_MAX_SECONDS"),"86400"))));
    }

    public static void main(String[] args) throws Exception {
        require(args.length==2 && args[0].matches("[A-Za-z][A-Za-z0-9_]{1,62}"));
        String url="jdbc:mysql://127.0.0.1:"+Integer.parseInt(System.getenv("PKI_MYSQL_PORT"))+"/"+args[0]+"?serverTimezone=UTC";
        var db=new JdbcTemplate(new org.springframework.jdbc.datasource.DriverManagerDataSource(url,
            System.getenv("PKI_CUSTODIAN_USER"),System.getenv("PKI_CUSTODIAN_PASSWORD")));
        var store=from(db,System::getenv);
        var result=args[1].equals("verify")?store.verify():store.seal(Long.parseLong(args[1]));
        System.out.println("sequence="+result.sequence()+" position="+result.position()+" pending="+result.pending());
    }
}

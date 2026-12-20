package com.pki.ca.service;

import com.pki.ca.crypto.Pkcs11HsmAdapter;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.sql.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Offline only. Run under a dedicated OS account, with all application writers fenced. */
public final class RecoveryVault {
    private static final int LIMIT=64*1024*1024;
    private static final SecureRandom RNG=new SecureRandom();
    private static final String FORMAT="PKI-2/mysql8/flyway9/softhsm2/";
    private static void check(boolean ok) {
        if(!ok) throw new IllegalStateException("Recovery rejected. Keep system isolated.");
    }

    private static String hash(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static byte[] envelope(String kind,byte[] input,byte[] key,boolean encrypt) throws Exception {
        check(key.length==32 && input.length<=LIMIT+4096);
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        var nonce=Arrays.copyOf(input,12);
        if(encrypt) RNG.nextBytes(nonce);
        cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        cipher.updateAAD((FORMAT+kind).getBytes(UTF_8));
        if(!encrypt) return cipher.doFinal(input,12,input.length-12);
        var result=Arrays.copyOf(nonce,12+cipher.getOutputSize(input.length));
        cipher.doFinal(input,0,input.length,result,12);
        return result;
    }

    private static void write(DataOutputStream out,String name,byte[] body) throws Exception {
        check(body.length<=LIMIT);
        out.writeUTF(name);
        out.writeUTF(hash(body));
        out.writeInt(body.length);
        out.write(body);
        check(out.size()<=LIMIT);
    }

    private static byte[] read(DataInputStream in) throws Exception {
        String digest=in.readUTF();
        int length=in.readInt();
        check(length>=0 && length<=LIMIT);
        byte[] result=in.readNBytes(length);
        check(result.length==length && digest.equals(hash(result)));
        return result;
    }

    private static byte[] archive(String checkpoint,Path store,byte[] sql) throws Exception {
        var buf=new ByteArrayOutputStream();
        var out=new DataOutputStream(buf);
        out.writeUTF(FORMAT+checkpoint);
        out.writeUTF(java.time.Instant.now().toString());
        out.writeUTF(System.getProperty("java.version"));
        if(sql!=null) write(out,"database.sql",sql);
        else {
            check(Files.isDirectory(store,LinkOption.NOFOLLOW_LINKS));
            try(var files=Files.walk(store)) {
                for(var p:files.sorted().toList()) {
                    check(!Files.isSymbolicLink(p));
                    if(Files.isDirectory(p)) continue;
                    check(Files.isRegularFile(p) && Files.size(p)<=LIMIT);
                    write(out,store.relativize(p).toString().replace('\\','/'),Files.readAllBytes(p));
                }
            }
        }
        return buf.toByteArray();
    }

    private static DataInputStream open(Path file,String kind,byte[] key,String checkpoint) throws Exception {
        check(Files.size(file)<=LIMIT+4096);
        var in=new DataInputStream(new ByteArrayInputStream(envelope(kind,Files.readAllBytes(file),key,false)));
        check(in.readUTF().equals(FORMAT+checkpoint));
        java.time.Instant.parse(in.readUTF());
        in.readUTF();
        return in;
    }

    private static byte[] mysql(String schema,byte[] input) throws Exception {
        boolean dump=input==null;
        var args=new ArrayList<String>();
        args.add(Path.of(System.getenv("PKI_MYSQL_BIN"),dump?"mysqldump.exe":"mysql.exe").toString());
        args.addAll(List.of("--no-defaults","--host=127.0.0.1","--port="+Integer.parseInt(System.getenv("PKI_MYSQL_PORT")),
            "--user="+System.getenv("PKI_RECOVERY_USER"),"--default-character-set=utf8mb4"));
        if(dump) args.addAll(List.of("--single-transaction","--skip-lock-tables","--no-tablespaces",
            "--set-gtid-purged=OFF","--skip-add-drop-table","--hex-blob","--skip-comments","--order-by-primary",
            "--skip-add-locks","--skip-dump-date","--column-statistics=0"));
        else args.add("--binary-mode");
        args.add(schema);
        var pb=new ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD);
        pb.environment().put("MYSQL_PWD",System.getenv("PKI_RECOVERY_PASSWORD"));
        pb.environment().remove("PHASE6_PIN");
        pb.environment().remove("RECOVERY_PIN");
        var process=pb.start();
        try {
            try(var stream=process.getOutputStream()) { if(!dump) stream.write(input); }
            byte[] bytes=process.getInputStream().readNBytes(LIMIT+1);
            check(bytes.length<=LIMIT && process.waitFor()==0);
            return bytes;
        } finally { if(process.isAlive()) process.destroyForcibly(); }
    }

    // Hash the schema and row contents independently of dump headers and server-specific DDL formatting.
    private static String digest(Connection con) throws Exception {
        var sha=MessageDigest.getInstance("SHA-256");
        var out=new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(),sha));
        var tables=new ArrayList<String>();
        try(var st=con.createStatement();var rows=st.executeQuery("show full tables where Table_type='BASE TABLE'")) {
            while(rows.next()) tables.add(rows.getString(1));
        }
        Collections.sort(tables);
        for(String table:tables) {
            check(table.matches("[a-zA-Z0-9_]+"));
            out.writeUTF(table);
            try(var st=con.createStatement();var rs=st.executeQuery("select * from "+table+" order by "+
                    (table.equals("user_roles")?"1,2":"1"))) {
                var meta=rs.getMetaData();
                out.writeInt(meta.getColumnCount());
                for(int i=1;i<=meta.getColumnCount();i++) {
                    out.writeUTF(meta.getColumnName(i));
                    out.writeUTF(meta.getColumnTypeName(i));
                    out.writeInt(meta.getPrecision(i));
                    out.writeInt(meta.isNullable(i));
                }
                while(rs.next()) {
                    out.writeBoolean(true);
                    for(int i=1;i<=meta.getColumnCount();i++) {
                        byte[] bytes=rs.getBytes(i);
                        out.writeInt(bytes==null?-1:bytes.length);
                        if(bytes!=null) out.write(bytes);
                    }
                }
                out.writeBoolean(false);
            }
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    private static void reconcile(JdbcTemplate db) {
        for(String sql:List.of(
            "select count(*) from flyway_schema_history where success=1 and version='9'",
            "select count(*) from ca_authorities where status='ACTIVE'"))
            check(db.queryForObject(sql,Integer.class)==1);
        for(String sql:List.of(
            "select count(*) from flyway_schema_history where success=0 or cast(version as unsigned)>9",
            "select count(*) from system_configurations where config_key not in ('auth.max_failed_attempts','auth.lockout_duration_minutes','auth.jwt_expiration_minutes','auth.refresh_token_expiration_hours','system.environment_name')",
            "select count(*)-count(distinct serial_number) from certificates",
            "select count(*) from crl_records r left join crl_sequences s on s.ca_id=r.ca_id where s.ca_id is null",
            "select count(*) from ca_authorities where status not in ('ACTIVE','RETIRING','RETIRED','DECOMMISSIONED')",
            "select count(*) from signing_journal j left join certificates c on c.request_id=j.request_id and c.ca_id=j.ca_id and binary c.serial_number=binary j.serial_number where j.signed_pem is null or c.id is null or binary trim(j.signed_pem)<>binary trim(c.certificate_pem)",
            "select count(*) from certificates c left join revocation_records r on r.certificate_id=c.id where (c.status='REVOKED')<>(r.certificate_id is not null) or r.ca_id<>c.ca_id or binary r.serial_number<>binary c.serial_number",
            "select count(*) from crl_sequences s where s.last_crl_number<>coalesce((select max(r.crl_number) from crl_records r where r.ca_id=s.ca_id),0)"))
            check(db.queryForObject(sql,Integer.class)==0);
    }

    private static void verifyKeys(JdbcTemplate db,Pkcs11HsmAdapter token,String pin) throws Exception {
        token.initialize();
        var factory=CertificateFactory.getInstance("X.509");
        for(var row:db.queryForList("select id,hsm_key_alias,certificate_pem,chain_pem from ca_authorities where status in ('ACTIVE','RETIRING')")) {
            var cert=LeafIdentity.parse((String)row.get("certificate_pem"));
            var chain=new ArrayList<>(factory.generateCertificates(new ByteArrayInputStream(((String)row.get("chain_pem")).getBytes(UTF_8))));
            check(chain.size()==2 && chain.getFirst().equals(cert));
            IssuerPolicy.verify(cert,(X509Certificate)chain.getLast(),pin);
            var alias=(String)row.get("hsm_key_alias");
            check(token.getPublicKey(alias).equals(cert.getPublicKey()) && token.getPrivateKey(alias).getEncoded()==null);
            String algo=cert.getPublicKey().getAlgorithm().equals("RSA")?"SHA256withRSA":"SHA256withECDSA";
            var signer=token.createContentSigner(alias,algo);
            var challenge=new byte[32];
            RNG.nextBytes(challenge);
            signer.getOutputStream().write(challenge);
            var verifier=Signature.getInstance(algo);
            verifier.initVerify(cert);
            verifier.update(challenge);
            check(verifier.verify(signer.getSignature()));
            var id=row.get("id");
            var bytes=db.queryForObject("select crl_der_bytes from crl_records r join crl_sequences s on s.ca_id=r.ca_id and s.last_crl_number=r.crl_number where r.ca_id=?",byte[].class,id);
            var crl=(X509CRL)factory.generateCRL(new ByteArrayInputStream(bytes));
            crl.verify(cert.getPublicKey());
            var holder=new org.bouncycastle.cert.X509CRLHolder(bytes);
            var number=org.bouncycastle.asn1.x509.CRLNumber.getInstance(
                holder.getExtension(org.bouncycastle.asn1.x509.Extension.cRLNumber).getParsedValue()).getCRLNumber();
            check(crl.getIssuerX500Principal().equals(cert.getSubjectX500Principal()) &&
                number.longValueExact()==db.queryForObject("select last_crl_number from crl_sequences where ca_id=?",Long.class,id));
            check(crl.getNextUpdate().after(new java.util.Date()) && !crl.getThisUpdate().after(new java.util.Date()));
            for(var leaf:db.queryForList("select certificate_pem,status from certificates where ca_id=?",id)) {
                var x=LeafIdentity.parse((String)leaf.get("certificate_pem"));
                x.verify(cert.getPublicKey());
                if(x.getNotAfter().after(new java.util.Date())) check(crl.isRevoked(x)=="REVOKED".equals(leaf.get("status")));
            }
        }
    }

    private static void audit(JdbcTemplate db,String event,String checkpoint) {
        check(checkpoint.matches("[a-f0-9-]{36}"));
        System.err.println("{\"utc\":\""+java.time.Instant.now()+"\",\"severity\":\"INFO\",\"event\":\""+event+
            "\",\"workflow\":\""+checkpoint+"\"}");
        ExpirationService.audit(db,event,System.getProperty("user.name"),"checkpoint",checkpoint,
            java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
    }

    static Path managed(Path root,String input) throws Exception {
        Path p=Path.of(input);
        check(p.isAbsolute() && p.normalize().equals(p) && p.getParent()!=null && p.getParent().toRealPath().equals(root)
            && !Files.isSymbolicLink(p) && (!Files.exists(p) || p.toRealPath().getParent().equals(root)));
        return p;
    }

    static int retention(int days) {
        check(days>=35 && days<=3650);
        return days;
    }

    private static void custody(JdbcTemplate db) throws Exception {
        if(db.queryForObject("select required_seq from ops_custody where id=1",Long.class)>0
                || System.getenv("PKI_AUDIT_DIR")!=null || Boolean.parseBoolean(System.getenv("APP_OPS_AUDIT_REQUIRED")))
            com.pki.ca.ops.AuditCustody.from(db,System::getenv).verify();
    }

    private static String digestFile(Path file) throws Exception {
        check(Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) && Files.size(file)<=LIMIT+4096);
        return hash(Files.readAllBytes(file));
    }

    private static void verifyPair(Path data,Path keys,byte[] dk,byte[] tk,String witness) throws Exception {
        try(var database=open(data,"db",dk,witness);var token=open(keys,"token",tk,witness)) {
            check(database.readUTF().equals("database.sql") && read(database).length>0 && database.available()==0);
            check(token.available()>0);
            while(token.available()>0) { token.readUTF(); read(token); }
        }
    }

    public static void main(String[] args) throws Exception {
        check(args.length>=5);
        String mode=args[0],schema=args[1];
        check(schema.matches("[a-zA-Z][a-zA-Z0-9_]{1,62}"));
        var root=Path.of(System.getProperty("pki.recovery.root",System.getenv("PKI_RECOVERY_ROOT"))).toRealPath();
        Path vault=managed(root,args[2]),store=managed(root,args[3]);
        check(Files.isDirectory(vault));
        int days=retention(Integer.parseInt(System.getenv().getOrDefault("PKI_RETENTION_DAYS","35")));
        check(!store.startsWith(vault) && !vault.startsWith(store));
        Path data=vault.resolve("database.gcm"),keys=vault.resolve("token.gcm");
        String user=Objects.requireNonNull(System.getenv("PKI_RECOVERY_USER"));
        var url="jdbc:mysql://127.0.0.1:"+Integer.parseInt(System.getenv("PKI_MYSQL_PORT"))+"/"+schema+"?serverTimezone=UTC";
        try(var con=DriverManager.getConnection(url,user,System.getenv("PKI_RECOVERY_PASSWORD"))) {
            var db=new JdbcTemplate(new SingleConnectionDataSource(con,true));
            if(mode.equals("release")) {
                check(args.length==6 && args[5].matches("[A-Fa-f0-9]{64}"));
                String checkpoint=args[4].split("/",-1)[0];
                check(args[4].equals(checkpoint+"/"+digest(con)));
                check(checkpoint.equals(db.queryForObject("select checkpoint_id from ca_control where restricted=1 and id=1",String.class)));
                reconcile(db);
                custody(db);
                verifyKeys(db,new Pkcs11HsmAdapter(System.getenv("RECOVERY_LIBRARY"),
                    Integer.parseInt(System.getenv("RECOVERY_SLOT")),System.getenv("RECOVERY_PIN"),"Recovery"),args[5]);
                con.setAutoCommit(false);
                audit(db,"RESTORE_VERIFIED",checkpoint);
                check(db.update("update ops_backup set result='RESTORED' where id=? and result='STARTED'",checkpoint)==1);
                db.update("insert into ops_exercise(snapshot_id,completed_at,outcome,operator_id) values(?,utc_timestamp(),'VERIFIED',?)",
                    checkpoint,System.getProperty("user.name"));
                check(db.update("update ca_control set restricted=0,restored_at=utc_timestamp() where id=1 and restricted=1")==1);
                con.commit();
                return;
            }
            check(args.length>=6);
            var dk=Files.readAllBytes(managed(root,args[4]));
            var tk=Files.readAllBytes(managed(root,args[5]));
            check(!MessageDigest.isEqual(dk,tk) && dk.length==32 && tk.length==32);
            if(mode.equals("verify")) {
                check(args.length==7 && args[6].matches("[a-f0-9-]{36}/[a-f0-9]{64}"));
                String id=args[6].split("/")[0];
                try {
                    verifyPair(data,keys,dk,tk,args[6]);
                    check(db.update("update ops_backup set result='VERIFIED',verified_at=utc_timestamp() where id=? and data_digest=? and token_digest=?",
                        id,digestFile(data),digestFile(keys))==1);
                    audit(db,"BACKUP_VERIFIED",id);
                } catch(Exception failure) {
                    db.update("update ops_backup set result='INVALID' where id=?",id);
                    audit(db,"BACKUP_INTEGRITY_FAILED",id);
                    throw failure;
                }
                return;
            }
            if(mode.equals("backup")) {
                check(!Files.exists(data) && !Files.exists(keys));
                reconcile(db);
                custody(db);
                String id=UUID.randomUUID().toString();
                db.update("insert into ops_backup(id,started_at,retain_until,result) values(?,utc_timestamp(),timestampadd(day,?,utc_timestamp()),'STARTED')",id,days);
                try {
                check(db.update("update ca_control set restricted=1,checkpoint_id=?,backup_time=utc_timestamp() where id=1 and restricted=0",id)==1);
                audit(db,"BACKUP_STARTED",id);
                String witness=id+"/"+digest(con);
                byte[] sql=mysql(schema,null);
                check(witness.equals(id+"/"+digest(con)));
                Files.write(data,envelope("db",archive(witness,null,sql),dk,true),StandardOpenOption.CREATE_NEW);
                Files.write(keys,envelope("token",archive(witness,store,null),tk,true),StandardOpenOption.CREATE_NEW);
                verifyPair(data,keys,dk,tk,witness);
                db.update("update ops_backup set result='VERIFIED',verified_at=utc_timestamp(),data_digest=?,token_digest=? where id=?",
                    digestFile(data),digestFile(keys),id);
                audit(db,"BACKUP_CREATED",id);
                check(db.update("update ca_control set restricted=0 where id=1 and restricted=1")==1);
                System.out.println(witness);
                } catch(Exception failure) {
                    db.update("update ops_backup set result='FAILED' where id=?",id);
                    throw failure;
                }
                return;
            }
            check(mode.equals("restore") && args.length==7 && !Files.exists(store));
            check(db.queryForObject("select count(*) from information_schema.tables where table_schema=database()",Integer.class)==0);
            String id=args[6].split("/",-1)[0];
            digestFile(data);
            digestFile(keys);
            var database=open(data,"db",dk,args[6]);
            check(database.readUTF().equals("database.sql"));
            var sql=read(database);
            check(database.available()==0);
            var token=open(keys,"token",tk,args[6]);
            check(token.available()>0);
            Files.createDirectory(store);
            while(token.available()>0) {
                String name=token.readUTF();
                check(name.matches("[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*") &&
                    !Arrays.asList(name.split("/")).contains(".."));
                Path path=store.resolve(name).normalize();
                check(path.startsWith(store) && !path.equals(store));
                Files.createDirectories(path.getParent());
                Files.write(path,read(token),StandardOpenOption.CREATE_NEW);
            }
            mysql(schema,sql);
            check(args[6].equals(id+"/"+digest(con)));
            reconcile(db);
            check(db.queryForObject("select restricted from ca_control where id=1",Integer.class)==1);
        }
    }
}

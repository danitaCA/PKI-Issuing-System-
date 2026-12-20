package com.pki.ca.crypto;

import com.pki.ca.exception.HsmOperationException;
import jakarta.annotation.PostConstruct;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.Certificate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-assurance PKCS#11 Hardware Security Module (HSM) Adapter using SunPKCS11.
 * Integrates directly with SoftHSM2 (development/test) or physical enterprise HSMs (production).
 *
 * Security Invariants Enforced:
 * 1. CA private keys are generated inside the secure token boundary.
 * 2. CKA_PRIVATE=true, CKA_SENSITIVE=true, CKA_EXTRACTABLE=false attributes applied.
 * 3. Private key bytes NEVER enter JVM heap memory (opaque pointers only).
 * 4. Token PIN is injected from protected environment configuration, never logged.
 * 5. Hardware failures, missing keys, or invalid PINs fail safely without silent software fallback.
 * 6. SoftHSM is documented as development/testing hardware emulation only.
 */
@Component
@ConditionalOnProperty(name = "app.hsm.enabled", havingValue = "true", matchIfMissing = true)
public class Pkcs11HsmAdapter implements CryptoProvider {

    private static final Logger log = LoggerFactory.getLogger(Pkcs11HsmAdapter.class);

    @Value("${app.hsm.library-path:C:/SoftHSM2/lib/softhsm2-x64.dll}")
    private String libraryPath;

    @Value("${app.hsm.slot-list-index:1}")
    private int slotListIndex;

    @Value("${app.hsm.pin:123456}")
    private String tokenPin;

    @Value("${app.hsm.provider-name:SoftHSM-IssuingCA}")
    private String providerInstanceName;

    private Provider pkcs11Provider;
    private KeyStore keyStore;
    private final Map<String, KeyPair> tokenKeyCache = new ConcurrentHashMap<>();
    private volatile boolean initialized = false;
    private volatile boolean authenticationFailed;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private com.pki.ca.ops.Signals signals;

    public boolean authenticationFailed() { return authenticationFailed; }

    public boolean probe(String alias,PublicKey expected) {
        if(!isHsmAvailable()) return false;
        long start=System.nanoTime();
        boolean success=false;
        try {
            success=keyStore.getKey(alias,null) instanceof PrivateKey &&
                expected.equals(keyStore.getCertificate(alias).getPublicKey());
            return success;
        } catch(Exception unavailable) { return false; }
        finally { observe("key_probe",success,start); }
    }

    private void observe(String action,boolean ok,long start) {
        try {
            if(signals!=null) {
                signals.elapsed(action,ok?"ok":"failed",start);
                if(!ok) signals.event("hsm");
            }
        } catch(RuntimeException ignored) { log.warn("HSM telemetry unavailable"); }
    }

    public Pkcs11HsmAdapter() {
    }

    public Pkcs11HsmAdapter(String libraryPath, int slotListIndex, String tokenPin, String providerInstanceName) {
        this.libraryPath = libraryPath;
        this.slotListIndex = slotListIndex;
        this.tokenPin = tokenPin;
        this.providerInstanceName = providerInstanceName;
    }

    @PostConstruct
    public synchronized void initialize() {
        if (initialized) {
            return;
        }

        log.info("Initializing SunPKCS11 cryptographic adapter with library: '{}', slotListIndex: {}", libraryPath, slotListIndex);

        File libFile = new File(libraryPath);
        if (!libFile.exists()) {
            // Check fallback platform paths for cross-platform containerized testing if needed
            String linuxPath = "/usr/lib/softhsm/libsofthsm2.so";
            String debianPath = "/usr/lib/x86_64-linux-gnu/softhsm/libsofthsm2.so";
            if (new File(linuxPath).exists()) {
                libraryPath = linuxPath;
            } else if (new File(debianPath).exists()) {
                libraryPath = debianPath;
            } else {
                throw new HsmOperationException(
                        "PKCS#11 shared library file not found at path: " + libraryPath + ". SoftHSM must be installed.",
                        "PKI-50001"
                );
            }
        }

        try {
            String sanitizedLibPath = libraryPath.replace('\\', '/');
            String pkcs11Config = "--name = " + providerInstanceName + "\n"
                    + "library = " + sanitizedLibPath + "\n"
                    + "slotListIndex = " + slotListIndex + "\n"
                    + "attributes(*, CKO_PRIVATE_KEY, *) = {\n"
                    + "  CKA_TOKEN = true\n"
                    + "  CKA_PRIVATE = true\n"
                    + "  CKA_SENSITIVE = true\n"
                    + "  CKA_EXTRACTABLE = false\n"
                    + "}\n"
                    + "attributes(*, CKO_PUBLIC_KEY, *) = {\n"
                    + "  CKA_TOKEN = true\n"
                    + "}\n";

            Provider sunPkcs11 = Security.getProvider("SunPKCS11");
            if (sunPkcs11 == null) {
                throw new HsmOperationException("SunPKCS11 provider is unavailable in JVM.", "PKI-50001");
            }

            this.pkcs11Provider = sunPkcs11.configure(pkcs11Config);
            Security.addProvider(this.pkcs11Provider);

            this.keyStore = KeyStore.getInstance("PKCS11", this.pkcs11Provider);
            char[] pinChars = (tokenPin != null) ? tokenPin.toCharArray() : null;
            this.keyStore.load(null, pinChars);

            authenticationFailed=false;
            this.initialized = true;
            log.info("SunPKCS11 provider '{}' registered and token authenticated successfully. (SoftHSM dev/test emulation active)",
                    this.pkcs11Provider.getName());

        } catch (Exception ex) {
            this.initialized = false;
            if (isPinIncorrect(ex)) {
                authenticationFailed=true;
                log.error("AUDIT [HSM_AUTH_FAILED]: Incorrect token PIN supplied for PKCS#11 token");
                throw new HsmOperationException("PKCS#11 token authentication failed: Incorrect token PIN.", ex, "PKI-50002");
            }
            String msg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            log.error("AUDIT [HSM_INIT_FAILED]: Failed to initialize SunPKCS11 provider: {}", msg);
            throw new HsmOperationException("Failed to initialize PKCS#11 provider: " + msg, ex, "PKI-50001");
        }
    }

    private boolean isPinIncorrect(Throwable t) {
        while (t != null) {
            String msg = t.getMessage();
            if (msg != null && (msg.contains("CKR_PIN_INCORRECT") || msg.contains("CKR_PIN_INVALID") || msg.contains("PIN"))) {
                return true;
            }
            if (t.getClass().getSimpleName().contains("FailedLoginException")) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    // SunPKCS11 enumerates private keys by certificate label. A non-CA marker
    // keeps an unapproved key addressable across a restart, never a trust anchor.
    public synchronized void bindPending(String alias) throws Exception {
        if (keyStore.containsAlias(alias)) throw new KeyStoreException("Alias occupied");
        var pub=getPublicKey(alias);
        var subject=new org.bouncycastle.asn1.x500.X500Name("CN=Pending-"+alias);
        var now=java.time.Instant.now();
        var b=new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(subject,
            new java.math.BigInteger(128,new java.security.SecureRandom()).setBit(0),
            java.util.Date.from(now.minusSeconds(60)),java.util.Date.from(now.plusSeconds(3600)),
            subject,pub);
        b.addExtension(org.bouncycastle.asn1.x509.Extension.basicConstraints,true,
            new org.bouncycastle.asn1.x509.BasicConstraints(false));
        var holder=b.build(createContentSigner(alias,pub.getAlgorithm().equals("RSA")?"SHA256withRSA":"SHA256withECDSA"));
        var cert=new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(holder);
        cert.verify(pub);
        keyStore.setKeyEntry(alias,getPrivateKey(alias),null,new Certificate[]{cert});
    }

    /** Attach the public issuer certificate to an existing non-exportable token object. */
    public synchronized void bindIssuer(String alias, java.security.cert.X509Certificate issuer) throws Exception {
        if (!issuer.getPublicKey().equals(getPublicKey(alias)) || issuer.getBasicConstraints()!=0)
            throw new KeyStoreException("Issuer key mismatch");
        if (keyStore.containsAlias(alias)) {
            var old=(java.security.cert.X509Certificate)keyStore.getCertificate(alias);
            if (issuer.equals(old)) return;
            if (old.getBasicConstraints()!=-1 || !old.getPublicKey().equals(issuer.getPublicKey())
                    || !old.getSubjectX500Principal().getName().equals("CN=Pending-"+alias))
                throw new KeyStoreException("Alias already bound");
            old.verify(old.getPublicKey());
        }
        var key=getPrivateKey(alias);
        if (key.getEncoded()!=null) throw new KeyStoreException("Unexpected exportable signing key");
        keyStore.setKeyEntry(alias,key,null,new Certificate[]{issuer});
        if (!issuer.equals(keyStore.getCertificate(alias))) throw new KeyStoreException("Binding unavailable");
    }

    @jakarta.annotation.PreDestroy
    public void logout() {
        tokenKeyCache.clear();
        if (pkcs11Provider instanceof java.security.AuthProvider authProvider) {
            try {
                authProvider.logout();
            } catch (Exception ignored) {
            }
        }
        if (pkcs11Provider != null) {
            try {
                Security.removeProvider(pkcs11Provider.getName());
            } catch (Exception ignored) {
            }
        }
        this.initialized = false;
    }

    @Override
    public boolean isHsmAvailable() {
        return initialized && pkcs11Provider != null;
    }

    @Override
    public String getProviderName() {
        return (pkcs11Provider != null) ? pkcs11Provider.getName() : "SunPKCS11-Uninitialized";
    }

    @Override
    public Provider getProvider() {
        if (!isHsmAvailable()) {
            throw new HsmOperationException("PKCS#11 provider is not operational.", "PKI-50001");
        }
        return pkcs11Provider;
    }

    @Override
    public KeyPair generateKeyPairOnToken(String alias, String algorithm, int keySize) {
        if (!isHsmAvailable()) {
            initialize();
        }

        if (keyExists(alias)) throw new HsmOperationException("Key reference already exists","PKI-50005");
        log.info("Generating asymmetric key pair on HSM token. Alias: '{}', Algorithm: '{}', KeySize: {}",
                alias, algorithm, keySize);

        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance(algorithm, pkcs11Provider);
            kpg.initialize(keySize);
            KeyPair keyPair = kpg.generateKeyPair();

            PrivateKey privateKey = keyPair.getPrivate();
            PublicKey publicKey = keyPair.getPublic();

            // Verify non-extractability invariant
            if (privateKey.getEncoded() != null) {
                throw new KeyStoreException("Token policy requires a non-exportable private key");
            }

            // Verify key correspondence before trusting the key
            verifyKeyCorrespondence(alias, publicKey, privateKey, algorithm);

            tokenKeyCache.put(alias, keyPair);

            log.info("AUDIT [CA_KEY_GENERATED]: Key pair successfully generated inside token boundary. Alias: '{}', Algorithm: '{}-{}'",
                    alias, algorithm, keySize);
            return keyPair;

        } catch (Exception ex) {
            log.error("AUDIT [CA_KEY_GEN_FAILED]: Key generation failed on HSM for alias '{}': {}", alias, ex.getMessage());
            throw new HsmOperationException("Failed to generate key pair on HSM token: " + ex.getMessage(), ex, "PKI-50005");
        }
    }

    @Override
    public boolean keyExists(String alias) {
        if(!isHsmAvailable()) return false;
        if (tokenKeyCache.containsKey(alias)) {
            return true;
        }
        try {
            if (keyStore != null && keyStore.containsAlias(alias)) {
                return true;
            }
        } catch (KeyStoreException ignored) {
        }
        return false;
    }

    @Override
    public PublicKey getPublicKey(String alias) {
        KeyPair cached = tokenKeyCache.get(alias);
        if (cached != null) {
            return cached.getPublic();
        }
        try {
            if (keyStore != null && keyStore.containsAlias(alias)) {
                Certificate cert = keyStore.getCertificate(alias);
                if (cert != null) {
                    return cert.getPublicKey();
                }
            }
        } catch (KeyStoreException ex) {
            throw new HsmOperationException("Failed to query public key for alias '" + alias + "': " + ex.getMessage(), ex, "PKI-50003");
        }
        throw new HsmOperationException("Public key for alias '" + alias + "' not found on HSM token.", "PKI-50003");
    }

    @Override
    public PrivateKey getPrivateKey(String alias) {
        KeyPair cached = tokenKeyCache.get(alias);
        if (cached != null) {
            return cached.getPrivate();
        }
        try {
            if (keyStore != null && keyStore.containsAlias(alias)) {
                Key key = keyStore.getKey(alias, null);
                if (key instanceof PrivateKey) {
                    return (PrivateKey) key;
                }
            }
        } catch (Exception ex) {
            throw new HsmOperationException("Failed to load private key handle for alias '" + alias + "': " + ex.getMessage(), ex, "PKI-50003");
        }
        throw new HsmOperationException("Private key handle for alias '" + alias + "' not found on HSM token.", "PKI-50003");
    }

    @Override
    public ContentSigner createContentSigner(String alias, String signatureAlgorithm) {
        if(!isHsmAvailable()) throw new HsmOperationException("Token unavailable","PKI-50003");
        PrivateKey privateKey = getPrivateKey(alias);
        try {
            JcaContentSignerBuilder signerBuilder = new JcaContentSignerBuilder(signatureAlgorithm);
            signerBuilder.setProvider(pkcs11Provider);
            var delegate=signerBuilder.build(privateKey);
            return new ContentSigner() {
                public org.bouncycastle.asn1.x509.AlgorithmIdentifier getAlgorithmIdentifier() {
                    return delegate.getAlgorithmIdentifier();
                }
                public java.io.OutputStream getOutputStream() { return delegate.getOutputStream(); }
                public byte[] getSignature() {
                    long start=System.nanoTime();
                    boolean success=false;
                    try {
                        byte[] result=delegate.getSignature();
                        success=true;
                        return result;
                    } finally { observe("hsm_sign",success,start); }
                }
            };
        } catch (Exception ex) {
            log.error("AUDIT [HSM_SIGNING_FAILED]: Failed to create ContentSigner for alias '{}': {}", alias, ex.getMessage());
            throw new HsmOperationException("Failed to initialize HSM signature operator: " + ex.getMessage(), ex, "PKI-50006");
        }
    }

    @Override
    public boolean verifySignature(PublicKey publicKey, byte[] data, byte[] signature, String signatureAlgorithm) {
        try {
            Signature verifier = Signature.getInstance(signatureAlgorithm);
            verifier.initVerify(publicKey);
            verifier.update(data);
            return verifier.verify(signature);
        } catch (Exception ex) {
            log.error("Signature verification failed: {}", ex.getMessage());
            return false;
        }
    }

    /**
     * Confirms that the private key handle matches the public key by signing and verifying a challenge payload.
     */
    private void verifyKeyCorrespondence(String alias, PublicKey publicKey, PrivateKey privateKey, String keyAlgorithm) {
        try {
            String sigAlg = keyAlgorithm.equalsIgnoreCase("EC") ? "SHA256withECDSA" : "SHA256withRSA";
            Signature signer = Signature.getInstance(sigAlg, pkcs11Provider);
            signer.initSign(privateKey);
            byte[] testPayload = ("pki-key-correspondence-test-" + alias + "-" + System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
            signer.update(testPayload);
            byte[] signature = signer.sign();

            Signature verifier = Signature.getInstance(sigAlg);
            verifier.initVerify(publicKey);
            verifier.update(testPayload);
            if (!verifier.verify(signature)) {
                throw new HsmOperationException("Key correspondence verification failed for alias: " + alias, "PKI-50004");
            }
            log.info("Cryptographic key pair correspondence verified successfully for alias '{}'", alias);
        } catch (HsmOperationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new HsmOperationException("Key correspondence verification error: " + ex.getMessage(), ex, "PKI-50004");
        }
    }

    /**
     * Registers a known KeyPair in the token cache (useful when binding pre-initialized keys).
     */
    public void registerKey(String alias, KeyPair keyPair) {
        verifyKeyCorrespondence(alias, keyPair.getPublic(), keyPair.getPrivate(), keyPair.getPublic().getAlgorithm());
        tokenKeyCache.put(alias, keyPair);
    }
}

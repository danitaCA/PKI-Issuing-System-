package com.pki.ca.ops;

import java.nio.file.*;
import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"prod","production"})
public class ProductionPolicy {
    static void validateDeployment(Environment env) {
        String password=env.getProperty("spring.datasource.password","");
        String module=env.getProperty("app.hsm.library-path","");
        if(password.length()<16 || password.equals("AppPassSecure123!") || password.equals("RootPassSecure123!")
            || env.getProperty("spring.datasource.username","").matches("(?i)root|\\s*")
            || !env.getProperty("spring.datasource.url","").matches(
                "jdbc:mysql://[A-Za-z0-9.-]+(:[0-9]{1,5})?/[A-Za-z0-9_]+\\?sslMode=VERIFY_IDENTITY(&serverTimezone=UTC)?")
            || module.isBlank() || module.toLowerCase(java.util.Locale.ROOT).contains("softhsm")
            || !Path.of(module).isAbsolute()
            || env.getProperty("debug",Boolean.class,false) || env.getProperty("trace",Boolean.class,false)
            || env.getProperty("springdoc.api-docs.enabled",Boolean.class,true)
            || env.getProperty("springdoc.swagger-ui.enabled",Boolean.class,true)
            || !env.getProperty("server.forward-headers-strategy","none").equalsIgnoreCase("none")
            || env.getProperty("spring.flyway.baseline-on-migrate",Boolean.class,true)
            || env.getProperty("app.publication.origin","").isBlank())
            throw new IllegalStateException("Unsafe production deployment");
        com.pki.ca.service.IssuerPolicy.origin(env.getRequiredProperty("app.publication.origin"));
    }

    public ProductionPolicy(Environment env,AuditGuard audit) {
        validateDeployment(env);
        if(!env.getProperty("app.ops.audit-required",Boolean.class,false)
            || env.getProperty("app.security.bootstrap-admin.enabled",Boolean.class,true)
            || env.containsProperty("PKI_RECOVERY_PASSWORD") || env.containsProperty("PKI_CUSTODIAN_PASSWORD")
            || !env.getProperty("server.error.include-stacktrace","never").equalsIgnoreCase("never")
            || !env.getProperty("server.error.include-message","never").equalsIgnoreCase("never")
            || !env.getProperty("management.endpoints.web.exposure.include","health").equals("health")
            || !env.getProperty("management.endpoint.health.show-details","never").equals("never")
            || env.getProperty("app.ops.issuance-failures",Integer.class,3)<1
            || env.getProperty("app.ops.issuance-failures",Integer.class,3)>10000)
            throw new IllegalStateException("Unsafe production operational settings");
        for(String origin:env.getProperty("app.security.cors.allowed-origins","").split(","))
            com.pki.ca.service.IssuerPolicy.origin(origin.trim());
        if(env.containsProperty("PKI_SCRAPE_TOKEN") && env.getProperty("PKI_SCRAPE_TOKEN","").length()<32)
            throw new IllegalStateException("Invalid metrics credential");
        Path directory=Path.of(env.getRequiredProperty("PKI_AUDIT_DIR"));
        if(Files.isWritable(directory) || Files.isWritable(Path.of(env.getRequiredProperty("PKI_AUDIT_KEY_FILE"))))
            throw new IllegalStateException("Read-only checkpoint custody required");
        audit.verify();
    }
}

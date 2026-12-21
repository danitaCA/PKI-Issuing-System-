package com.pki.ca.ops;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.*;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.beans.factory.ObjectProvider;
import com.pki.ca.exception.HsmOperationException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class DeploymentTest {
    MockEnvironment safe() {
        return new MockEnvironment()
            .withProperty("spring.datasource.password",UUID.randomUUID().toString())
            .withProperty("spring.datasource.username","service")
            .withProperty("spring.datasource.url","jdbc:mysql://db:3306/pki?sslMode=VERIFY_IDENTITY")
            .withProperty("app.hsm.library-path",Path.of("vendor.so").toAbsolutePath().toString())
            .withProperty("app.publication.origin","https://ca.example.org")
            .withProperty("spring.flyway.baseline-on-migrate","false")
            .withProperty("springdoc.api-docs.enabled","false")
            .withProperty("springdoc.swagger-ui.enabled","false");
    }

    @Test void rejectsAmbiguousDatabaseTls() {
        ProductionPolicy.validateDeployment(safe());
        assertThrows(IllegalStateException.class,()->ProductionPolicy.validateDeployment(safe()
            .withProperty("spring.datasource.url","jdbc:mysql://db/pki?sslMode=VERIFY_IDENTITY&sslMode=DISABLED")));
        assertThrows(IllegalStateException.class,()->ProductionPolicy.validateDeployment(safe()
            .withProperty("spring.datasource.username","root")));
    }

    @Test void rejectsDevelopmentSettings() {
        for(String key:new String[]{"debug","trace","springdoc.api-docs.enabled","springdoc.swagger-ui.enabled",
                "spring.flyway.baseline-on-migrate"})
            assertThrows(IllegalStateException.class,()->ProductionPolicy.validateDeployment(safe().withProperty(key,"true")));
        assertThrows(IllegalStateException.class,()->ProductionPolicy.validateDeployment(safe()
            .withProperty("app.hsm.library-path","/lib/libsofthsm2.so")));
        assertThrows(IllegalStateException.class,()->ProductionPolicy.validateDeployment(safe()
            .withProperty("server.forward-headers-strategy","framework")));
    }

    @Test @SuppressWarnings("unchecked")
    void overloadDoesNotReachJournalAndReleasesOnFailure() throws Throwable {
        ObjectProvider<Signals> signals=mock(ObjectProvider.class);
        var metrics=mock(Signals.class);
        when(signals.getObject()).thenReturn(metrics);
        ObjectProvider<AuditGuard> guard=mock(ObjectProvider.class);
        when(guard.getObject()).thenReturn(mock(AuditGuard.class));
        var advice=new OperationAdvice(signals,guard,null);
        var point=mock(ProceedingJoinPoint.class);
        var signature=mock(Signature.class);
        when(signature.getName()).thenReturn("issueCertificate");
        when(point.getSignature()).thenReturn(signature);
        var entered=new CountDownLatch(3);
        var release=new CountDownLatch(1);
        when(point.proceed()).thenAnswer(invocation->{
            entered.countDown();
            assertTrue(release.await(10,TimeUnit.SECONDS));
            throw new IllegalStateException("simulated outage");
        });
        try(var executor=Executors.newFixedThreadPool(3)) {
            try {
                for(int i=0;i<3;i++) executor.submit(()->assertThrows(IllegalStateException.class,()->advice.measure(point)));
                assertTrue(entered.await(10,TimeUnit.SECONDS));
                assertThrows(HsmOperationException.class,()->advice.measure(point));
                verify(point,times(3)).proceed();
                verify(metrics).event("capacity");
            } finally { release.countDown(); }
        }
        assertThrows(IllegalStateException.class,()->advice.measure(point));
        verify(point,times(4)).proceed();
    }
}

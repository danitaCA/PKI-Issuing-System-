package com.pki.ca.ops;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.encoder.EncoderBase;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/** Only fixed event names and server-generated context are serialized. */
public final class SafeEncoder extends EncoderBase<ILoggingEvent> {
    public byte[] headerBytes() { return null; }
    public byte[] footerBytes() { return null; }
    public byte[] encode(ILoggingEvent event) {
        var fields=event.getMDCPropertyMap();
        String id=fields.getOrDefault("requestId","");
        if(!id.matches("[a-f0-9-]{36}")) id="";
        String operation=fields.getOrDefault("operation","system");
        if(!operation.matches("[a-z_]{1,24}")) operation="system";
        String source=event.getLoggerName();
        String component=source.startsWith("com.pki.ca.")?source.substring(source.lastIndexOf('.')+1):"framework";
        if(!component.matches("[A-Za-z0-9]{1,64}")) component="application";
        String workflow=fields.getOrDefault("workflow","");
        if(!workflow.matches("(request|issuer)-[0-9]{1,19}")) workflow="";
        String kind="event";
        String template=event.getMessage();
        if(template!=null) {
            if(template.startsWith("AUDIT [")) {
                int end=template.indexOf(']');
                if(end>7 && end<64 && template.substring(7,end).matches("[A-Z_]+")) kind=template.substring(7,end);
            } else if(template.equals("Dependency sample failed")) kind="DEPENDENCY_FAILURE";
            else if(template.startsWith("PKI operation ")) kind="OPERATION";
            else if(template.equals("Request complete")) kind="REQUEST";
        }
        String outcome=fields.getOrDefault("outcome","");
        if(!outcome.matches("[a-z0-9_]{1,16}")) outcome="";
        return ("{\"utc\":\""+Instant.ofEpochMilli(event.getTimeStamp())+"\",\"severity\":\""+event.getLevel()+
            "\",\"component\":\""+component+"\",\"event\":\""+kind+"\",\"operation\":\""+operation+
            "\",\"outcome\":\""+outcome+"\",\"workflow\":\""+workflow+"\",\"requestId\":\""+id+"\"}\n").getBytes(StandardCharsets.UTF_8);
    }
}

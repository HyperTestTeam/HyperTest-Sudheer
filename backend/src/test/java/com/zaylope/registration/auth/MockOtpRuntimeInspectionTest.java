package com.zaylope.registration.auth;

import java.net.URI;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Explicit read-only selection of clearly labelled, unpaid synthetic accounts; never prints contacts. */
@EnabledIfEnvironmentVariable(named="LOCAL_MOCK_RUNTIME_INSPECT",matches="true")
class MockOtpRuntimeInspectionTest {
    @Test void identifyAuthorizedSyntheticCandidatesWithoutChangingRecords()throws Exception {
        String url=System.getenv("DB_URL");var target=URI.create(url.substring(5));
        assertEquals("/zaylope",target.getPath());assertTrue(Set.of("localhost","127.0.0.1").contains(target.getHost()));
        var candidates=new ArrayList<Map<String,Object>>();
        try(var connection=DriverManager.getConnection(url,System.getenv("DB_USERNAME"),System.getenv("DB_PASSWORD"))){
            connection.setReadOnly(true);connection.setAutoCommit(false);
            try(var query=connection.prepareStatement("""
                SELECT a.applicant_id,a.mobile_number,a.email_address,a.mobile_verified,a.email_verified_at,a.email_verification_method
                FROM applicants a WHERE
                ((a.email_address LIKE '%@example.com' OR a.email_address LIKE '%@example.org' OR a.email_address LIKE '%@example.net')
                OR ((LOWER(a.full_name) LIKE 'test%' OR LOWER(a.full_name) LIKE 'qa %' OR LOWER(a.full_name) LIKE 'fixture%' OR LOWER(a.full_name) LIKE 'synthetic%')
                AND (a.email_address LIKE '%@example.dev' OR LOWER(a.email_address) LIKE 'test%' OR LOWER(a.email_address) LIKE 'qa%' OR LOWER(a.email_address) LIKE 'synthetic%')))
                AND a.payment_status <> 'PAID'
                AND NOT EXISTS (SELECT 1 FROM affiliate_memberships m WHERE m.applicant_id=a.applicant_id)
                ORDER BY a.applicant_id LIMIT 10
                """)){
                try(var rows=query.executeQuery()){while(rows.next()){
                    var row=new LinkedHashMap<String,Object>();row.put("id",rows.getLong(1));row.put("mobile",rows.getString(2));row.put("email",rows.getString(3));
                    row.put("mobileVerified",rows.getBoolean(4));String method=rows.getString(6);
                    row.put("emailTrusted",rows.getTimestamp(5)!=null&&Set.of("OTP","GOOGLE").contains(method==null?"":method));candidates.add(row);
                }}
            }finally{connection.rollback();}
        }
        Files.writeString(Path.of("target/local-otp-synthetic-targets.json"),new tools.jackson.databind.ObjectMapper().writeValueAsString(candidates));
        System.out.println("Read-only synthetic candidates="+candidates.size()+"; contacts retained only in ignored local target artifact");
    }
}

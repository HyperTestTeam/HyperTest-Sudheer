package com.zaylope.registration.credentials;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicantPasswordCredentialRepository extends JpaRepository<ApplicantPasswordCredential, Long> {
    java.util.Optional<ApplicantPasswordCredential> findByApplicantId(long applicantId);
    boolean existsByApplicantId(Long applicantId);
}

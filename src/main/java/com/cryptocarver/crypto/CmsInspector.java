package com.cryptocarver.crypto;

import com.cryptocarver.service.RevocationValidationService;
import com.cryptocarver.crypto.CmsInspectionReport.*;
import eu.europa.esig.dss.model.DSSDocument;
import eu.europa.esig.dss.model.InMemoryDocument;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.validation.SignedDocumentValidator;
import eu.europa.esig.dss.validation.reports.Reports;
import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.ASN1Set;
import org.bouncycastle.asn1.cms.CMSAlgorithmProtection;
import org.bouncycastle.asn1.cms.CMSAttributes;
import org.bouncycastle.asn1.cms.CMSObjectIdentifiers;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.asn1.ess.SigningCertificate;
import org.bouncycastle.asn1.ess.SigningCertificateV2;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.smime.SMIMECapability;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509CRLHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.*;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.operator.DefaultAlgorithmNameFinder;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.util.Store;
import org.bouncycastle.util.encoders.Base64;
import org.bouncycastle.util.encoders.Hex;

import java.io.ByteArrayInputStream;
import java.security.KeyStore;
import java.security.cert.*;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class CmsInspector {
    public static final int MAX_CMS_SIZE = 16 * 1024 * 1024; // 16 MiB

    public CmsInspectionReport inspect(byte[] inputBytes) throws Exception {
        return inspect(inputBytes, null, null);
    }

    public CmsInspectionReport inspect(byte[] inputBytes, byte[] detachedContent, KeyStore trustStore) throws Exception {
        return inspect(inputBytes, detachedContent, trustStore, false, List.of());
    }

    /** CMS/CAdES validation with explicit opt-in online revocation and local CRL evidence. */
    public CmsInspectionReport inspect(byte[] inputBytes, byte[] detachedContent, KeyStore trustStore,
                                       boolean onlineRevocation, List<DSSDocument> localCrls) throws Exception {
        if (inputBytes == null || inputBytes.length == 0) {
            throw new IllegalArgumentException("CMS input is empty");
        }
        if (inputBytes.length > MAX_CMS_SIZE) {
            throw new IllegalArgumentException("CMS input exceeds maximum size of 16 MiB");
        }

        byte[] derBytes = decodeIfNecessary(inputBytes);

        try (ASN1InputStream asn1Stream = new ASN1InputStream(new ByteArrayInputStream(derBytes))) {
            Object obj = asn1Stream.readObject();
            ContentInfo info = ContentInfo.getInstance(obj);
            if (info == null) {
                throw new IllegalArgumentException("Not a valid CMS/PKCS#7 object (no ContentInfo found)");
            }

            ASN1ObjectIdentifier contentType = info.getContentType();

            if (CMSObjectIdentifiers.signedData.equals(contentType)) {
                return inspectSignedData(derBytes, detachedContent, trustStore, onlineRevocation, localCrls);
            } else if (CMSObjectIdentifiers.envelopedData.equals(contentType)) {
                return inspectEnvelopedData(derBytes);
            } else if (CMSObjectIdentifiers.authenticatedData.equals(contentType)) {
                return createUnsupportedReport(CmsContentType.AUTHENTICATED_DATA, contentType.getId());
            } else if (CMSObjectIdentifiers.compressedData.equals(contentType)) {
                return createUnsupportedReport(CmsContentType.COMPRESSED_DATA, contentType.getId());
            } else {
                return createUnsupportedReport(CmsContentType.UNKNOWN, contentType.getId());
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Failed to parse CMS: " + e.getMessage(), e);
        }
    }

    private byte[] decodeIfNecessary(byte[] input) {
        String str = new String(input);
        if (str.contains("-----BEGIN PKCS7-----") || str.contains("-----BEGIN CMS-----")) {
            // Very basic PEM extractor for CMS
            String b64 = str.replaceAll("-----[A-Z0-9 ]+-----", "").replaceAll("\\s+", "");
            return Base64.decode(b64);
        } else if (str.matches("^[a-zA-Z0-9+/=\\s]+$") && !str.trim().isEmpty() && input[0] != 0x30) {
            try {
                return Base64.decode(str.replaceAll("\\s+", ""));
            } catch (Exception ignored) {}
        }
        return input;
    }

    private CmsInspectionReport createUnsupportedReport(CmsContentType type, String oid) {
        return new CmsInspectionReport(type, oid, "Unsupported or Unknown",
                ContentState.NOT_APPLICABLE, null, null,
                Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(),
                Collections.singletonList("CMS type " + oid + " is not fully supported for inspection."));
    }

    private CmsInspectionReport inspectSignedData(byte[] derBytes, byte[] detachedContent, KeyStore trustStore,
                                                  boolean onlineRevocation, List<DSSDocument> suppliedLocalCrls) throws Exception {
        CMSSignedData signedData;
        ContentState contentState = ContentState.UNKNOWN;
        List<String> warnings = new ArrayList<>();
        List<ValidationStep> validationSteps = new ArrayList<>();
        Long contentSize = null;

        validationSteps.add(new ValidationStep("CMS Structure", ValidationState.VALID, "Parseable SignedData"));

        if (detachedContent != null) {
            signedData = new CMSSignedData(new CMSProcessableByteArray(detachedContent), derBytes);
            contentState = ContentState.DETACHED;
            contentSize = (long) detachedContent.length;
        } else {
            signedData = new CMSSignedData(derBytes);
            if (signedData.getSignedContent() != null) {
                contentState = ContentState.ENCAPSULATED;
                byte[] contentBytes = (byte[]) signedData.getSignedContent().getContent();
                contentSize = contentBytes != null ? (long) contentBytes.length : null;
            } else {
                contentState = ContentState.DETACHED;
                warnings.add("Detached signature, but no original content provided.");
            }
        }

        // Validate content availability
        if (contentState == ContentState.DETACHED && detachedContent == null) {
            validationSteps.add(new ValidationStep("Content", ValidationState.NOT_EVALUATED, "Detached content missing"));
        } else {
            validationSteps.add(new ValidationStep("Content", ValidationState.VALID, "Content present (" + contentState + ")"));
        }

        Store<X509CertificateHolder> certStore = signedData.getCertificates();
        SignerInformationStore signers = signedData.getSignerInfos();

        List<CertificateSummary> certificates = extractCertificates(certStore);
        List<SignerInfoSummary> signerSummaries = new ArrayList<>();

        JcaX509CertificateConverter certConverter = new JcaX509CertificateConverter().setProvider("BC");

        for (SignerInformation signer : signers.getSigners()) {
            String sid = signer.getSID().getIssuer() != null
                    ? signer.getSID().getIssuer().toString() + " #" + signer.getSID().getSerialNumber()
                    : "SKI: " + Arrays.toString(signer.getSID().getSubjectKeyIdentifier());

            String digestAlg = signer.getDigestAlgOID();
            String encAlg = signer.getEncryptionAlgOID();

            ValidationState sigValid = ValidationState.NOT_EVALUATED;
            ValidationState certValid = ValidationState.NOT_EVALUATED;

            Collection<X509CertificateHolder> certCollection = certStore.getMatches(signer.getSID());
            X509Certificate signerCert = null;
            String signature = "The content is missing";
            String certificate = "It is not included in the CMS";

            if (!certCollection.isEmpty()) {
                signerCert = certConverter.getCertificate(certCollection.iterator().next());
                // Without its mark: here the state says it.
                certificate = KeyMaterialInspector.status(signerCert, java.time.Instant.now()).substring(2);
                try {
                    signerCert.checkValidity(new Date());
                    certValid = ValidationState.VALID;
                } catch (Exception e) {
                    certValid = ValidationState.INVALID;
                    warnings.add("Signer certificate for " + sid + " is expired or not yet valid.");
                }
            } else {
                signature = "The signer certificate is missing";
                warnings.add("Signer certificate for " + sid + " not found in CMS.");
            }

            if (signerCert != null && (contentState == ContentState.ENCAPSULATED || detachedContent != null)) {
                try {
                    SignerInformationVerifier verifier = new JcaSimpleSignerInfoVerifierBuilder().setProvider("BC").build(signerCert);
                    if (signer.verify(verifier)) {
                        sigValid = ValidationState.VALID;
                        signature = "The signature is correct";
                    } else {
                        sigValid = ValidationState.INVALID;
                        signature = "The signature was not made with the key of the certificate";
                    }
                } catch (org.bouncycastle.cms.CMSSignerDigestMismatchException e) {
                    sigValid = ValidationState.INVALID;
                    signature = "The content is not the one that was signed";
                } catch (CMSVerifierCertificateNotValidException e) {
                    sigValid = ValidationState.ERROR;
                    signature = "The certificate was not in date when it was signed";
                    warnings.add("Error verifying signature for " + sid + ": " + e.getMessage());
                } catch (Exception e) {
                    sigValid = ValidationState.ERROR;
                    signature = "The signature could not be checked";
                    warnings.add("Error verifying signature for " + sid + ": " + e.getMessage());
                }
            }

            Map<String, String> signedAttrs = extractAttributes(signer.toASN1Structure().getAuthenticatedAttributes());
            Map<String, String> unsignedAttrs = extractAttributes(signer.toASN1Structure().getUnauthenticatedAttributes());

            signerSummaries.add(new SignerInfoSummary(sid, digestAlg, encAlg, sigValid, certValid, signature, certificate, signedAttrs, unsignedAttrs));
        }

        // Aggregate validation steps
        boolean allSigsValid = !signerSummaries.isEmpty();
        boolean anySigEvaluated = false;
        boolean allCertsValid = !signerSummaries.isEmpty();
        boolean anyCertEvaluated = false;

        for (SignerInfoSummary s : signerSummaries) {
            if (s.getSignatureValid() == ValidationState.VALID || s.getSignatureValid() == ValidationState.INVALID || s.getSignatureValid() == ValidationState.ERROR) {
                anySigEvaluated = true;
                if (s.getSignatureValid() != ValidationState.VALID) allSigsValid = false;
            } else {
                allSigsValid = false;
            }

            if (s.getCertificateValid() == ValidationState.VALID || s.getCertificateValid() == ValidationState.INVALID) {
                anyCertEvaluated = true;
                if (s.getCertificateValid() != ValidationState.VALID) allCertsValid = false;
            } else {
                allCertsValid = false;
            }
        }

        validationSteps.add(new ValidationStep("Signature/Integrity",
            anySigEvaluated ? (allSigsValid ? ValidationState.VALID : ValidationState.INVALID) : ValidationState.NOT_EVALUATED,
            told(signerSummaries, SignerInfoSummary::getSignatureValid, SignerInfoSummary::getSignatureDetail, "All the signatures are correct")));

        validationSteps.add(new ValidationStep("Signer Certificate",
            anyCertEvaluated ? (allCertsValid ? ValidationState.VALID : ValidationState.INVALID) : ValidationState.NOT_EVALUATED,
            told(signerSummaries, SignerInfoSummary::getCertificateValid, SignerInfoSummary::getCertificateDetail, "All the certificates are in date")));

        CMSOperations.CadesProfile cadesProfile = CMSOperations.inspectCadesProfile(derBytes);
        if (cadesProfile.profile().startsWith("CAdES")) {
            validationSteps.add(new ValidationStep("CAdES-BES Certificate Binding",
                    cadesProfile.certificateBindingValid() ? ValidationState.VALID : ValidationState.INVALID,
                    cadesProfile.message()));
            CMSOperations.CadesTimestampStatus timestamp = CMSOperations.inspectCadesTimestamp(derBytes);
            if (timestamp.present()) {
                validationSteps.add(new ValidationStep("CAdES-T Signature Timestamp",
                        timestamp.imprintValid() ? ValidationState.VALID : ValidationState.INVALID,
                        timestamp.message()));
                if (trustStore != null && timestamp.imprintValid()) {
                    try {
                        org.bouncycastle.tsp.TimeStampToken token =
                                CMSOperations.cadesSignatureTimestampToken(derBytes);
                        Collection<X509CertificateHolder> tsaMatches =
                                token.getCertificates().getMatches(token.getSID());
                        if (tsaMatches.isEmpty()) {
                            throw new IllegalArgumentException("Timestamp token has no TSA signer certificate");
                        }
                        X509Certificate tsaCertificate = certConverter.getCertificate(tsaMatches.iterator().next());
                        validatePKIX(tsaCertificate, trustStore, token.getCertificates(), certConverter);
                        validationSteps.add(new ValidationStep("CAdES-T TSA Trust", ValidationState.VALID,
                                "TSA signer certificate chains to the supplied truststore"));
                    } catch (Exception e) {
                        validationSteps.add(new ValidationStep("CAdES-T TSA Trust", ValidationState.INVALID,
                                "TSA trust validation failed: " + e.getMessage()));
                    }
                } else {
                    validationSteps.add(new ValidationStep("CAdES-T TSA Trust", ValidationState.NOT_EVALUATED,
                            trustStore == null ? "No truststore provided" : "Timestamp integrity is invalid"));
                }
            }
            CMSOperations.CadesLongTermStatus longTerm =
                    CMSOperations.inspectCadesLongTermEvidence(derBytes);
            CMSOperations.CadesLongTermValidation longTermValidation =
                    CMSOperations.validateCadesLongTermEvidence(derBytes, new java.util.Date());
            validationSteps.add(new ValidationStep("CAdES-LT Evidence",
                    "CAdES-LT".equals(longTerm.level()) ? ValidationState.WARNING : ValidationState.NOT_EVALUATED,
                    "CAdES-LT".equals(longTerm.level())
                            ? longTermValidation.message()
                            : longTerm.message()));
        } else {
            validationSteps.add(new ValidationStep("CAdES Profile", ValidationState.NOT_EVALUATED,
                    cadesProfile.message()));
        }

        // Trust chain validation
        if (trustStore != null) {
            ValidationState trustState = ValidationState.VALID;
            StringBuilder trustDetails = new StringBuilder("PKIX path build ");
            boolean contentValid = !(contentState == ContentState.DETACHED && detachedContent == null);

            if (!anySigEvaluated || !allSigsValid || !anyCertEvaluated || !allCertsValid || !contentValid) {
                trustState = ValidationState.NOT_EVALUATED;
                trustDetails.setLength(0);
                trustDetails.append("Skipped due to invalid/missing signature or content");
            } else {
                for (SignerInformation signer : signers.getSigners()) {
                    Collection<X509CertificateHolder> certCollection = certStore.getMatches(signer.getSID());
                    if (!certCollection.isEmpty()) {
                        X509Certificate signerCert = certConverter.getCertificate(certCollection.iterator().next());
                        try {
                            validatePKIX(signerCert, trustStore, certStore, certConverter);
                        } catch (Exception e) {
                            trustState = ValidationState.INVALID;
                            trustDetails.append("failed: ").append(e.getMessage());
                            break; // fail fast
                        }
                    } else {
                        trustState = ValidationState.INVALID;
                        trustDetails.append("failed: missing signer cert");
                        break;
                    }
                }
            }
            if (trustState == ValidationState.VALID) {
                trustDetails.append("successful");
            }
            validationSteps.add(new ValidationStep("Trust Chain", trustState, trustDetails.toString()));
        } else {
            validationSteps.add(new ValidationStep("Trust Chain", ValidationState.NOT_EVALUATED, "No truststore provided"));
        }

        List<DSSDocument> localCrls = suppliedLocalCrls == null || suppliedLocalCrls.isEmpty()
                ? embeddedCrlEvidence(signedData) : List.copyOf(suppliedLocalCrls);
        RevocationValidationService.Result revocation = validateRevocation(
                derBytes, detachedContent, trustStore, onlineRevocation, localCrls);
        validationSteps.add(new ValidationStep("Revocation",
                revocationStepState(revocation.status()),
                "Status: " + revocation.status() + "; Evidence: " + revocation.evidence()
                        + (revocation.errors().isEmpty() ? "" : "; Reason: " + String.join("; ", revocation.errors()))));

        String contentOidStr = signedData.getSignedContentTypeOID();

        return new CmsInspectionReport(CmsContentType.SIGNED_DATA, contentOidStr, "SignedData",
                contentState, contentSize, null, signerSummaries, Collections.emptyList(),
                certificates, validationSteps, warnings, revocation);
    }

    /** What came out for the only signer; for several, that all are well or what is wrong with the first that is not. */
    private static String told(List<SignerInfoSummary> signers, Function<SignerInfoSummary, ValidationState> state,
                               Function<SignerInfoSummary, String> detail, String allWell) {
        if (signers.isEmpty()) return "There are no signers";
        if (signers.size() == 1) return detail.apply(signers.get(0));
        return signers.stream().filter(signer -> state.apply(signer) != ValidationState.VALID).findFirst()
                .map(signer -> "Signer " + (signers.indexOf(signer) + 1) + ": " + detail.apply(signer)).orElse(allWell);
    }

    private RevocationValidationService.Result validateRevocation(byte[] derBytes, byte[] detachedContent,
                                                                  KeyStore trustStore, boolean online,
                                                                  List<DSSDocument> localCrls) {
        if (!online && (localCrls == null || localCrls.isEmpty())) {
            return RevocationValidationService.Result.disabled(false);
        }
        List<String> endpoints = Collections.synchronizedList(new ArrayList<>());
        try {
            CommonCertificateVerifier verifier = new CommonCertificateVerifier();
            if (trustStore != null) {
                eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource trusted =
                        new eu.europa.esig.dss.spi.x509.CommonTrustedCertificateSource();
                Enumeration<String> aliases = trustStore.aliases();
                while (aliases.hasMoreElements()) {
                    java.security.cert.Certificate certificate = trustStore.getCertificate(aliases.nextElement());
                    if (certificate instanceof X509Certificate x509) trusted.addCertificate(
                            new eu.europa.esig.dss.model.x509.CertificateToken(x509));
                }
                verifier.setTrustedCertSources(trusted);
            }
            RevocationValidationService.configure(verifier,
                    new RevocationValidationService.Configuration(online, localCrls, endpoints::add));
            SignedDocumentValidator validator = SignedDocumentValidator.fromDocument(
                    new InMemoryDocument(derBytes, "cms.p7s"));
            validator.setCertificateVerifier(verifier);
            if (detachedContent != null) validator.setDetachedContents(
                    List.of(new InMemoryDocument(detachedContent, "content")));
            Reports reports = validator.validateDocument();
            RevocationValidationService.Result result = RevocationValidationService.classifyDssReport(online, !localCrls.isEmpty(),
                    reports.getXmlDetailedReport(), endpoints, List.of());
            if (result.status() == RevocationValidationService.Status.UNKNOWN && !localCrls.isEmpty()) {
                RevocationValidationService.Result local = classifyCmsLocalCrls(derBytes, localCrls, endpoints);
                if (local != null) return local;
            }
            return result;
        } catch (Exception | LinkageError failure) {
            RevocationValidationService.Status status = online
                    ? RevocationValidationService.Status.INDETERMINATE
                    : RevocationValidationService.Status.UNKNOWN;
            return new RevocationValidationService.Result(status,
                    localCrls == null || localCrls.isEmpty()
                            ? RevocationValidationService.Evidence.NONE : RevocationValidationService.Evidence.LOCAL,
                    endpoints, List.of(failure.getMessage() == null ? "Revocation validation did not complete" : failure.getMessage()));
        }
    }

    private RevocationValidationService.Result classifyCmsLocalCrls(byte[] cmsBytes, List<DSSDocument> evidence,
                                                                      List<String> endpoints) {
        try {
            CMSSignedData cms = new CMSSignedData(cmsBytes);
            JcaX509CertificateConverter converter = new JcaX509CertificateConverter().setProvider("BC");
            List<X509Certificate> certificates = new ArrayList<>();
            for (X509CertificateHolder holder : cms.getCertificates().getMatches(null)) certificates.add(converter.getCertificate(holder));
            List<X509CRL> crls = new ArrayList<>();
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            for (DSSDocument document : evidence) try (var input = document.openStream()) {
                crls.add((X509CRL) factory.generateCRL(input));
            }
            boolean checked = false;
            Date now = new Date();
            for (X509Certificate certificate : certificates) {
                if (certificate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal())) continue;
                X509CRL matching = crls.stream().filter(crl -> crl.getIssuerX500Principal().equals(certificate.getIssuerX500Principal()))
                        .filter(crl -> !crl.getThisUpdate().after(now) && (crl.getNextUpdate() == null || !crl.getNextUpdate().before(now)))
                        .findFirst().orElse(null);
                if (matching == null) return null;
                X509Certificate issuer = certificates.stream().filter(candidate -> candidate.getSubjectX500Principal()
                        .equals(certificate.getIssuerX500Principal())).findFirst().orElse(null);
                if (issuer == null) return null;
                matching.verify(issuer.getPublicKey());
                checked = true;
                if (matching.isRevoked(certificate)) return new RevocationValidationService.Result(
                        RevocationValidationService.Status.REVOKED, RevocationValidationService.Evidence.LOCAL, endpoints, List.of());
            }
            return checked ? new RevocationValidationService.Result(RevocationValidationService.Status.GOOD,
                    RevocationValidationService.Evidence.LOCAL, endpoints, List.of()) : null;
        } catch (Exception invalidEvidence) {
            return null;
        }
    }

    private ValidationState revocationStepState(RevocationValidationService.Status status) {
        return switch (status) {
            case GOOD -> ValidationState.VALID;
            case REVOKED -> ValidationState.INVALID;
            case UNKNOWN, INDETERMINATE -> ValidationState.WARNING;
            case DISABLED -> ValidationState.NOT_EVALUATED;
        };
    }

    private List<DSSDocument> embeddedCrlEvidence(CMSSignedData signedData) throws Exception {
        List<DSSDocument> result = new ArrayList<>();
        for (X509CRLHolder holder : signedData.getCRLs().getMatches(null)) {
            result.add(new InMemoryDocument(holder.getEncoded(), "embedded-crl.der"));
        }
        return List.copyOf(result);
    }

    private CmsInspectionReport inspectEnvelopedData(byte[] derBytes) throws Exception {
        CMSEnvelopedData envData = new CMSEnvelopedData(derBytes);
        List<String> warnings = new ArrayList<>();
        List<ValidationStep> validationSteps = new ArrayList<>();

        validationSteps.add(new ValidationStep("CMS Structure", ValidationState.VALID, "Parseable EnvelopedData"));

        String contentOid = envData.toASN1Structure().getContentType().getId();

        List<RecipientSummary> recipients = new ArrayList<>();
        for (RecipientInformation recipient : envData.getRecipientInfos().getRecipients()) {
            String sid = "Unknown";
            if (recipient.getRID() instanceof org.bouncycastle.cms.KeyTransRecipientId) {
                org.bouncycastle.cms.KeyTransRecipientId rid = (org.bouncycastle.cms.KeyTransRecipientId) recipient.getRID();
                sid = rid.getIssuer() != null
                        ? rid.getIssuer().toString() + " #" + rid.getSerialNumber()
                        : "SKI: " + Arrays.toString(rid.getSubjectKeyIdentifier());
            } else {
                sid = "RID type: " + recipient.getRID().getClass().getSimpleName();
            }
            recipients.add(new RecipientSummary(recipient.getClass().getSimpleName(), sid, recipient.getKeyEncryptionAlgOID()));
        }

        return new CmsInspectionReport(CmsContentType.ENVELOPED_DATA, contentOid, "EnvelopedData",
                ContentState.NOT_APPLICABLE, null, envData.getEncryptionAlgOID(), Collections.emptyList(),
                recipients, Collections.emptyList(), Collections.emptyList(), warnings);
    }

    private List<CertificateSummary> extractCertificates(Store<X509CertificateHolder> certStore) throws Exception {
        List<CertificateSummary> result = new ArrayList<>();
        JcaX509CertificateConverter certConverter = new JcaX509CertificateConverter().setProvider("BC");

        for (X509CertificateHolder holder : certStore.getMatches(null)) {
            X509Certificate cert = certConverter.getCertificate(holder);
            List<String> keyUsages = new ArrayList<>();
            boolean[] ku = cert.getKeyUsage();
            if (ku != null) {
                if (ku.length > 0 && ku[0]) keyUsages.add("digitalSignature");
                if (ku.length > 1 && ku[1]) keyUsages.add("nonRepudiation");
                if (ku.length > 2 && ku[2]) keyUsages.add("keyEncipherment");
                if (ku.length > 3 && ku[3]) keyUsages.add("dataEncipherment");
                if (ku.length > 4 && ku[4]) keyUsages.add("keyAgreement");
                if (ku.length > 5 && ku[5]) keyUsages.add("keyCertSign");
                if (ku.length > 6 && ku[6]) keyUsages.add("cRLSign");
            }
            if (cert.getExtendedKeyUsage() != null) {
                keyUsages.addAll(cert.getExtendedKeyUsage());
            }

            String fingerprint = new String(org.bouncycastle.util.encoders.Hex.encode(
                    java.security.MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())));

            result.add(new CertificateSummary(
                    cert.getSubjectX500Principal().getName(),
                    cert.getIssuerX500Principal().getName(),
                    cert.getSerialNumber().toString(16),
                    cert.getNotBefore().toString(),
                    cert.getNotAfter().toString(),
                    cert.getPublicKey().getAlgorithm(),
                    fingerprint,
                    keyUsages
            ));
        }
        return result;
    }

    /** From the message itself, because an AttributeTable does not keep their order. */
    private static Map<String, String> extractAttributes(ASN1Set set) {
        Map<String, String> attrs = new LinkedHashMap<>();
        if (set == null) return attrs;
        for (org.bouncycastle.asn1.ASN1Encodable one : set) {
            org.bouncycastle.asn1.cms.Attribute attr = org.bouncycastle.asn1.cms.Attribute.getInstance(one);
            List<String> values = new ArrayList<>();
            for (org.bouncycastle.asn1.ASN1Encodable value : attr.getAttrValues()) {
                values.add(attributeValue(attr.getAttrType(), value));
            }
            attrs.merge(attr.getAttrType().getId(), String.join(", ", values), (before, next) -> before + ", " + next);
        }
        return attrs;
    }

    /** What the attribute says; as it came when it is not one of the known ones or cannot be read as such. */
    private static String attributeValue(ASN1ObjectIdentifier type, org.bouncycastle.asn1.ASN1Encodable value) {
        try {
            if (PKCSObjectIdentifiers.pkcs_9_at_signingTime.equals(type)) {
                return utc(org.bouncycastle.asn1.cms.Time.getInstance(value).getDate());
            }
            if (PKCSObjectIdentifiers.id_aa_signingCertificate.equals(type)) {
                return Arrays.stream(SigningCertificate.getInstance(value).getCerts())
                        .map(id -> "SHA-1 " + Hex.toHexString(id.getCertHash())).collect(Collectors.joining(", "));
            }
            if (PKCSObjectIdentifiers.id_aa_signingCertificateV2.equals(type)) {
                return Arrays.stream(SigningCertificateV2.getInstance(value).getCerts())
                        .map(id -> algorithmName(id.getHashAlgorithm()) + " " + Hex.toHexString(id.getCertHash()))
                        .collect(Collectors.joining(", "));
            }
            if (CMSAttributes.cmsAlgorithmProtect.equals(type)) {
                CMSAlgorithmProtection protection = CMSAlgorithmProtection.getInstance(value);
                AlgorithmIdentifier other = protection.getSignatureAlgorithm() != null
                        ? protection.getSignatureAlgorithm() : protection.getMacAlgorithm();
                return algorithmName(protection.getDigestAlgorithm()) + ", " + algorithmName(other);
            }
            if (PKCSObjectIdentifiers.id_aa_signatureTimeStampToken.equals(type)) {
                return utc(new TimeStampToken(ContentInfo.getInstance(value)).getTimeStampInfo().getGenTime());
            }
            if (PKCSObjectIdentifiers.pkcs_9_at_smimeCapabilities.equals(type)) {
                List<String> said = new ArrayList<>();
                for (org.bouncycastle.asn1.ASN1Encodable one : ASN1Sequence.getInstance(value)) {
                    SMIMECapability capability = SMIMECapability.getInstance(one);
                    String name = new DefaultAlgorithmNameFinder().getAlgorithmName(capability.getCapabilityID());
                    said.add(capability.getParameters() instanceof ASN1Integer bits ? name + " (" + bits + ")" : name);
                }
                return String.join(", ", said);
            }
            if (value instanceof ASN1OctetString octets) {
                return Hex.toHexString(octets.getOctets());
            }
        } catch (Exception e) {
            return value.toString();
        }
        return value.toString();
    }

    private static String utc(Date date) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC).format(date.toInstant());
    }

    private static String algorithmName(AlgorithmIdentifier algorithm) {
        return new DefaultAlgorithmNameFinder().getAlgorithmName(algorithm).replaceFirst("^SHA(?=\\d+$)", "SHA-");
    }

    private void validatePKIX(X509Certificate targetCert, KeyStore trustStore, Store<X509CertificateHolder> certStore, JcaX509CertificateConverter certConverter) throws Exception {
        // Implement simple PKIX validation
        X509CertSelector selector = new X509CertSelector();
        selector.setCertificate(targetCert);

        PKIXBuilderParameters pkixParams = new PKIXBuilderParameters(trustStore, selector);
        pkixParams.setRevocationEnabled(false); // No network calls

        // Setup trust anchors from trustStore
        boolean hasAnchors = false;
        for (TrustAnchor ta : pkixParams.getTrustAnchors()) {
             if (ta != null) hasAnchors = true;
        }
        if (!hasAnchors) {
             throw new Exception("Truststore is empty or contains no trusted certs");
        }

        // Add intermediate certificates to CertStore
        if (certStore != null) {
            List<X509Certificate> certList = new ArrayList<>();
            for (X509CertificateHolder holder : certStore.getMatches(null)) {
                certList.add(certConverter.getCertificate(holder));
            }
            java.security.cert.CertStore certStoreObj = java.security.cert.CertStore.getInstance("Collection",
                    new java.security.cert.CollectionCertStoreParameters(certList));
            pkixParams.addCertStore(certStoreObj);
        }

        CertPathBuilder builder = CertPathBuilder.getInstance("PKIX");
        builder.build(pkixParams);
    }
}

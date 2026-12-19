package org.koitharu.kotatsu.core.network;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.PKIXCertPathBuilderResult;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * A narrowly scoped, time-limited exception candidate, not a general trust manager.
 * The exact public leaf was captured by the strict TLS diagnostic on 2026-12-19.
 * Historical PKIX validation is additional evidence, not current revocation verification.
 */
public final class SushiScanExpiredCertificate {
    public static final String SOURCE = "SUSHISCANFR";
    public static final String HOST = "sushiscan.fr";
    public static final String FINGERPRINT = "3114f7d9af4d76f65072ef09ea418dad58f2355cd0cc7109a207bd30c0710749";
    private static final long MAX_EXPIRATION_AGE = TimeUnit.DAYS.toMillis(60);
    private static final String SERVER_AUTH = "1.3.6.1.5.5.7.3.1";

    private SushiScanExpiredCertificate() { }

    public static void verify(X509Certificate[] chain, X509Certificate[] trustedIssuers, long nowMillis)
            throws CertificateException {
        try {
            if (chain == null || chain.length < 2 || trustedIssuers == null || trustedIssuers.length == 0) {
                throw new CertificateException("Incomplete chain or missing platform trust anchors");
            }
            X509Certificate leaf = chain[0];
            if (!FINGERPRINT.equals(fingerprint(leaf))) {
                throw new CertificateException("The observed leaf certificate has changed");
            }
            long expires = leaf.getNotAfter().getTime();
            if (nowMillis <= expires || nowMillis - expires > MAX_EXPIRATION_AGE) {
                throw new CertificateException("Certificate is outside the limited expiration window");
            }
            Date now = new Date(nowMillis);
            Date historicalDate = new Date(expires - 1000L);
            leaf.checkValidity(historicalDate);
            if (leaf.getBasicConstraints() >= 0 || !hasExactDnsName(leaf)
                    || leaf.getExtendedKeyUsage() == null || !leaf.getExtendedKeyUsage().contains(SERVER_AUTH)) {
                throw new CertificateException("The leaf is not a server certificate for the exact approved host");
            }
            boolean[] usage = leaf.getKeyUsage();
            if (usage == null || usage.length == 0 || !usage[0]) {
                throw new CertificateException("The leaf cannot be used for a TLS server signature");
            }
            for (int i = 1; i < chain.length; i++) {
                // The exception applies to the leaf only, not to any issuer.
                chain[i].checkValidity(now);
            }

            Set<TrustAnchor> anchors = new HashSet<>();
            for (X509Certificate anchor : trustedIssuers) {
                try {
                    anchor.checkValidity(now);
                    anchor.checkValidity(historicalDate);
                    anchors.add(new TrustAnchor(anchor, null));
                } catch (CertificateException ignored) {
                    // Never make an expired or not-yet-valid trust anchor eligible.
                }
            }
            if (anchors.isEmpty()) throw new CertificateException("No eligible platform trust anchors");
            X509CertSelector selector = new X509CertSelector();
            selector.setCertificate(leaf);
            PKIXBuilderParameters parameters = new PKIXBuilderParameters(anchors, selector);
            parameters.setDate(historicalDate);
            // This historical proof does not independently establish current revocation status.
            // The ordinary strict client must already have failed specifically due to expiry.
            // The user is informed of the residual risk before this isolated anonymous access.
            parameters.setRevocationEnabled(false);
            parameters.addCertStore(CertStore.getInstance("Collection",
                    new CollectionCertStoreParameters(Arrays.asList(chain))));
            PKIXCertPathBuilderResult result = (PKIXCertPathBuilderResult)
                    CertPathBuilder.getInstance("PKIX").build(parameters);
            List<? extends Certificate> path = result.getCertPath().getCertificates();
            if (path.isEmpty() || !leaf.equals(path.get(0))) {
                throw new CertificateException("The trusted path does not start with the expected leaf");
            }
            for (int i = 1; i < path.size(); i++) {
                ((X509Certificate) path.get(i)).checkValidity(now);
            }
            X509Certificate root = result.getTrustAnchor().getTrustedCert();
            if (root == null) throw new CertificateException("Missing trusted root certificate");
            root.checkValidity(now);
        } catch (GeneralSecurityException | RuntimeException failure) {
            if (failure instanceof CertificateException) throw (CertificateException) failure;
            throw new CertificateException("Cannot validate the scoped historical certificate path", failure);
        }
    }

    private static boolean hasExactDnsName(X509Certificate leaf) throws CertificateException {
        Collection<List<?>> names = leaf.getSubjectAlternativeNames();
        if (names == null) return false;
        for (List<?> name : names) {
            if (name.size() >= 2 && Integer.valueOf(2).equals(name.get(0))
                    && HOST.equalsIgnoreCase(String.valueOf(name.get(1)))) return true;
        }
        return false;
    }

    private static String fingerprint(X509Certificate leaf) throws GeneralSecurityException {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(leaf.getEncoded());
        final char[] hex = "0123456789abcdef".toCharArray();
        char[] text = new char[digest.length * 2];
        for (int i = 0; i < digest.length; i++) {
            int value = digest[i] & 255;
            text[i * 2] = hex[value >>> 4];
            text[i * 2 + 1] = hex[value & 15];
        }
        return new String(text);
    }
}

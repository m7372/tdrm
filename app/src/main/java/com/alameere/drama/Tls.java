package com.alameere.drama;

import android.content.Context;
import android.os.Build;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/**
 * Android 5/6 do not read network_security_config and lack newer root certificates
 * (Let's Encrypt ISRG, GlobalSign R6). Trust the system store plus the bundled roots.
 */
final class Tls {
    static void install(Context c) {
        if (Build.VERSION.SDK_INT >= 24) return; // handled by network_security_config.xml
        try {
            X509TrustManager sys = first(null);
            KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
            ks.load(null, null);
            CertificateFactory cf = CertificateFactory.getInstance("X.509");
            int[] ids = {R.raw.isrg_root_x1, R.raw.isrg_root_x2, R.raw.globalsign_root_r6};
            for (int i = 0; i < ids.length; i++) {
                try (InputStream in = c.getResources().openRawResource(ids[i])) { ks.setCertificateEntry("extra" + i, cf.generateCertificate(in)); }
            }
            X509TrustManager extra = first(ks);
            X509TrustManager both = new X509TrustManager() {
                @Override public void checkClientTrusted(X509Certificate[] ch, String t) throws CertificateException { sys.checkClientTrusted(ch, t); }
                @Override public void checkServerTrusted(X509Certificate[] ch, String t) throws CertificateException {
                    try { sys.checkServerTrusted(ch, t); } catch (CertificateException e) { extra.checkServerTrusted(ch, t); }
                }
                @Override public X509Certificate[] getAcceptedIssuers() {
                    X509Certificate[] a = sys.getAcceptedIssuers(), b = extra.getAcceptedIssuers();
                    X509Certificate[] o = new X509Certificate[a.length + b.length];
                    System.arraycopy(a, 0, o, 0, a.length); System.arraycopy(b, 0, o, a.length, b.length);
                    return o;
                }
            };
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{both}, null);
            HttpsURLConnection.setDefaultSSLSocketFactory(ctx.getSocketFactory());
        } catch (Exception ignored) {}
    }

    private static X509TrustManager first(KeyStore ks) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(ks);
        for (TrustManager t : f.getTrustManagers()) if (t instanceof X509TrustManager) return (X509TrustManager) t;
        throw new IllegalStateException("no trust manager");
    }
}

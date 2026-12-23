// SPDX-License-Identifier: AGPL-3.0-only
// Adapted from RedefineNCM_NPatch contributors' CoexistEntry.java; see THIRD_PARTY_NOTICES.md.
// Run with the LSPosed build-876 JAR on the JDK 21 classpath. Build-time only.
import java.io.File;
import java.io.IOException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import top.nkbe.nza.sign.GenericSignatureKey;
import top.nkbe.nza.sign.V2V3SchemeSigner;
import top.nkbe.nza.zip.ZipFile;
import top.nkbe.nza.zip.ZipMaker;

/** Rebuilds and signs a LSPosed archive without altering the staged manifest. */
public final class IntegrationEntry {
    private static final String MANIFEST = "AndroidManifest.xml";
    private static final String ORIGIN = "assets/npatch/origin.apk";

    private static void assemble(File client, File staged, File result, String bootstrap) throws IOException {
        // Ordinary ZIP repacking would invalidate the linked entries into the byte-exact original.
        try (var source = new ZipFile(client); var patch = new ZipFile(staged); var out = new ZipMaker(result)) {
            for (String name : new String[]{
                    MANIFEST,
                    "assets/npatch/config.json",
                    "assets/npatch/loader.bin",
                    bootstrap,
                    "assets/npatch/so/arm64-v8a/libnpatch.so",
                    "assets/npatch/so/x86_64/libnpatch.so",
                    "assets/npatch/modules/com.redstar.redefinebili.apk"}) {
                var entry = patch.getEntryNonNull(name);
                out.setMethod(entry.getMethod());
                out.putNextEntry(name);
                try (var in = patch.getInputStream(entry)) { out.writeFully(in); }
                out.closeEntry();
            }
            // At level 0 the installed APK is the class path, including the unmodified host DEX.
            var original = out.putNextHostEntry(ORIGIN, source);
            for (var entry : source.getEntries()) {
                String name = entry.getName();
                if (!name.equals(MANIFEST)) original.putNextVirtualEntry(name);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 6) {
            throw new IllegalArgumentException("Expected host, stage, output, key, alias and bootstrap");
        }
        File result = new File(args[2]);
        if (result.exists()) throw new IOException("Output must be new");
        String secret = System.getenv("REDEFINEBILI_STORE_PASS");
        if (secret == null || secret.isEmpty()) throw new IllegalArgumentException("Set REDEFINEBILI_STORE_PASS");
        assemble(new File(args[0]), new File(args[1]), result, args[5]);
        char[] password = secret.toCharArray();
        try {
            var keyStore = KeyStore.getInstance(new File(args[3]), password);
            var key = (PrivateKey) keyStore.getKey(args[4], password);
            var certificate = (X509Certificate) keyStore.getCertificate(args[4]);
            V2V3SchemeSigner.sign(result, new GenericSignatureKey(key, certificate), true, true);
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}

import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.jar.JarFile;

class VerifyBundleSigner {
    public static void main(String[] args) throws Exception {
        String expected = args[1];
        int verified = 0;
        try (var bundle = new JarFile(args[0], true)) {
            for (var entry : bundle.stream().toList()) {
                if (entry.isDirectory() || entry.getName().startsWith("META-INF/")) continue;
                try (var input = bundle.getInputStream(entry)) {
                    input.transferTo(OutputStream.nullOutputStream());
                }
                var signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1) {
                    throw new SecurityException("Expected exactly one verified signer for " + entry.getName());
                }
                var cert = signers[0].getSignerCertPath().getCertificates().getFirst();
                var digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded()));
                if (!expected.equals(digest)) {
                    throw new SecurityException("Unexpected release certificate for " + entry.getName());
                }
                verified++;
            }
        }
        if (verified == 0) throw new SecurityException("No signed bundle entries");
        System.out.printf("AAB certificate SHA-256: %s (%d verified entries)%n", expected, verified);
    }
}

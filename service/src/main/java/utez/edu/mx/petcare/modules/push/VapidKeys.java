package utez.edu.mx.petcare.modules.push;

import java.math.BigInteger;
import java.security.*;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.util.Arrays;
import java.util.Base64;

/** Utilidades de claves VAPID (curva P-256) en el formato base64url que usan los navegadores. */
public final class VapidKeys {
    private VapidKeys() {
    }

    private static ECParameterSpec params() throws GeneralSecurityException {
        AlgorithmParameters p = AlgorithmParameters.getInstance("EC");
        p.init(new ECGenParameterSpec("secp256r1"));
        return p.getParameterSpec(ECParameterSpec.class);
    }

    public static ECPrivateKey privateKey(String base64url) throws GeneralSecurityException {
        byte[] d = Base64.getUrlDecoder().decode(base64url);
        return (ECPrivateKey) KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), params()));
    }

    public static ECPublicKey publicKey(String base64url) throws GeneralSecurityException {
        byte[] raw = Base64.getUrlDecoder().decode(base64url);
        if (raw.length != 65 || raw[0] != 4) throw new InvalidKeySpecException("Clave pública VAPID inválida");
        ECPoint point = new ECPoint(new BigInteger(1, Arrays.copyOfRange(raw, 1, 33)), new BigInteger(1, Arrays.copyOfRange(raw, 33, 65)));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, params()));
    }

    static byte[] fixed32(BigInteger v) {
        byte[] b = v.toByteArray();
        if (b.length == 32) return b;
        byte[] out = new byte[32];
        if (b.length > 32) System.arraycopy(b, b.length - 32, out, 0, 32);
        else System.arraycopy(b, 0, out, 32 - b.length, b.length);
        return out;
    }

    public static String[] generate() throws GeneralSecurityException {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair kp = g.generateKeyPair();
        ECPublicKey pub = (ECPublicKey) kp.getPublic();
        byte[] raw = new byte[65];
        raw[0] = 4;
        System.arraycopy(fixed32(pub.getW().getAffineX()), 0, raw, 1, 32);
        System.arraycopy(fixed32(pub.getW().getAffineY()), 0, raw, 33, 32);
        byte[] d = fixed32(((ECPrivateKey) kp.getPrivate()).getS());
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return new String[]{enc.encodeToString(raw), enc.encodeToString(d)};
    }

    public static void printNewKeyPair() throws GeneralSecurityException {
        String[] k = generate();
        System.out.println("ENV_VAPID_PUBLIC_KEY=" + k[0]);
        System.out.println("ENV_VAPID_PRIVATE_KEY=" + k[1]);
    }
}

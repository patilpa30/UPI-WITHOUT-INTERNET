package com.example.upi_offline.crypto;


import com.example.upi_offline.model.PaymentInstruction;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;

@Service
public class HybridCryptoService {
    // Server ki public key se AES key lock karne ka 'recipe' (RSA with OAEP padding for high security)
    private static final String RSA_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";

    // Data ko fast encrypt karne aur tampering check karne ke liye (AES-GCM mode)
    private static final String AES_TRANSFORMATION = "AES/GCM/NoPadding";

    // AES key ki length (256-bit is industry standard for high security)
    private static final int AES_KEY_BITS = 256;

    // IV means Initialization vector (Random starter) ki length - GCM mode ke liye hamesha 12 bytes best hoti hai
    private static final int GCM_IV_BYTES = 12;

    // Security seal (Tag) ki length - 128 bits matlab 16 bytes ka checksum --> tag ko check krte hai server side pe for checking tampering
    private static final int GCM_TAG_BITS = 128;

    // 2048-bit RSA key se jab AES key encrypt hoti hai, toh result hamesha 256 bytes ka hi nikalta hai
    private static final int RSA_ENCRYPTED_KEY_BYTES = 256;


    private final SecureRandom rng = new SecureRandom();
    private final ObjectMapper json = new ObjectMapper();


    @Autowired
    private ServerKeyHolder serverKey;

    public String encrypt(PaymentInstruction instruction, PublicKey serverPublicKey) throws Exception{
        byte[] plaintext = json.writeValueAsBytes(instruction);

        //generate one time AES key
        KeyGenerator kg = KeyGenerator.getInstance("AES");
        kg.init(AES_KEY_BITS);
        SecretKey aesKey = kg.generateKey();

        //AES-GCM encrypt
        byte[] iv = new byte[GCM_IV_BYTES];
        //create random IV
        rng.nextBytes(iv);

        Cipher aes = Cipher.getInstance(AES_TRANSFORMATION);
        aes.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
        //create ciphertext
        byte[] aesCiphertext = aes.doFinal(plaintext);

        //encrypt aes key using rsa-oaep

        Cipher rsa = Cipher.getInstance(RSA_TRANSFORMATION);
        //MGF1 (Mask Generation Function): Ye wo function hai jo random "mask" banata hai taaki encryption har baar unique dikhe.
        OAEPParameterSpec oaep = new OAEPParameterSpec(
                "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

        rsa.init(Cipher.ENCRYPT_MODE, serverPublicKey,oaep);
        byte[] encryptedAesKey = rsa.doFinal(aesKey.getEncoded());

        //Pack : [encrypted AES key][IV][AES ciphertext + tag]
        ByteBuffer buf = ByteBuffer.allocate(encryptedAesKey.length + iv.length + aesCiphertext.length);
        buf.put(encryptedAesKey);
        buf.put(iv);
        buf.put(aesCiphertext);

        return Base64.getEncoder().encodeToString(buf.array());
    }

    /*
     Decrypt with the server's private key.
      If anything has been tampered with — wrong key, modified ciphertext,
      truncated input — this throws.
     */

    public PaymentInstruction decrypt(String base64Ciphertext) throws Exception{
        byte[] all = Base64.getDecoder().decode(base64Ciphertext);

        if(all.length < RSA_ENCRYPTED_KEY_BYTES + GCM_IV_BYTES + GCM_TAG_BITS / 8){
            throw new IllegalArgumentException("Ciphertext too short");
        }

        //UnPack
        byte[] encryptedAesKey = new byte[RSA_ENCRYPTED_KEY_BYTES];
        byte[] iv = new byte[GCM_IV_BYTES];
        byte[] aesCiphertext = new byte[all.length - RSA_ENCRYPTED_KEY_BYTES - GCM_IV_BYTES];


        ByteBuffer buf = ByteBuffer.wrap(all);
        buf.get(encryptedAesKey);
        buf.get(iv);
        buf.get(aesCiphertext);

        //rsa decrypt aes key
        Cipher rsa = Cipher.getInstance(RSA_TRANSFORMATION);
        OAEPParameterSpec oaep = new OAEPParameterSpec(
                "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

        rsa.init(Cipher.DECRYPT_MODE, serverKey.getPrivateKey(),oaep);
        byte[] aesKeyBytes = rsa.doFinal(encryptedAesKey);
        SecretKey aesKey = new SecretKeySpec(aesKeyBytes,"AES");

        //AES_GCM decryption + verify Tag
        Cipher aes = Cipher.getInstance(AES_TRANSFORMATION);
        aes.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_BITS,iv));
        byte[] plaintext = aes.doFinal(aesCiphertext);

        //Bhai, ye jo bytes (JSON) hain, isko wapas padho aur PaymentInstruction naam ki Java class ka ek naya object bana kar usme saara data bhar do (deserialize kar do)."
        return json.readValue(plaintext , PaymentInstruction.class);


    }

    /**
     * SHA-256 of the ciphertext. THIS is the idempotency key.
     *
     * Why ciphertext and not packetId? Because intermediates can rewrite packetId
     * but cannot forge a valid ciphertext for a different payload. Two delivered
     * copies of the same packet have identical ciphertexts, hence identical hashes.
     */

    public String hashCiphertext(String base64Ciphertext) throws Exception{
        MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
        byte[] hash = sha256.digest(base64Ciphertext.getBytes());
        StringBuilder hex = new StringBuilder();
        for(byte b : hash){
            hex.append(String.format("%02x", b));
        }

        return hex.toString();
    }



}

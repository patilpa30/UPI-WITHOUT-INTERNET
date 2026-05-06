package com.example.upi_offline;

import com.example.upi_offline.crypto.HybridCryptoService;
import com.example.upi_offline.crypto.ServerKeyHolder;
import com.example.upi_offline.model.PaymentInstruction;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class UpiOfflineApplicationTests {

	@Autowired
	private HybridCryptoService crypto;

	@Autowired
	private ServerKeyHolder keyHolder;

	@Test
	void contextLoads() {
		System.out.println("🔹 Checking Spring context...");
		assertNotNull(crypto, "Crypto service should not be null");
		assertNotNull(keyHolder, "KeyHolder should not be null");
		System.out.println("✅ Spring context loaded successfully\n");
	}

	@Test
	void testEncryptDecrypt() throws Exception {

		System.out.println("🔹 Creating PaymentInstruction...");

		PaymentInstruction p = new PaymentInstruction();
		p.setSenderVpa("alice@upi");
		p.setReceiverVpa("bob@upi");
		p.setAmount(BigDecimal.valueOf(500));
		p.setPinHash("hashed-pin");
		p.setSignedAt(System.currentTimeMillis());
		p.setNonce(UUID.randomUUID().toString());

		// ASSERT input
		assertNotNull(p.getSenderVpa());
		assertNotNull(p.getReceiverVpa());
		assertTrue(p.getAmount().compareTo(BigDecimal.ZERO) > 0);

		System.out.println("📦 Original Object: " + p.getSenderVpa() + " → " + p.getReceiverVpa() + " ₹" + p.getAmount());

		// 🔐 Encrypt
		System.out.println("\n🔐 Encrypting...");
		String cipher = crypto.encrypt(p, keyHolder.getPublicKey());

		assertNotNull(cipher, "Ciphertext should not be null");
		assertTrue(cipher.length() > 50, "Ciphertext should be long (encrypted)");

		System.out.println("🔑 Ciphertext: " + cipher.substring(0, 50) + "...");

		// 🔓 Decrypt
		System.out.println("\n🔓 Decrypting...");
		PaymentInstruction result = crypto.decrypt(cipher);

		assertNotNull(result, "Decrypted object should not be null");

		// ASSERT equality
		assertEquals(p.getSenderVpa(), result.getSenderVpa(), "Sender should match");
		assertEquals(p.getReceiverVpa(), result.getReceiverVpa(), "Receiver should match");
		assertEquals(p.getAmount(), result.getAmount(), "Amount should match");
		assertEquals(p.getNonce(), result.getNonce(), "Nonce should match");

		System.out.println("📦 Decrypted Object: " + result.getSenderVpa() + " → " + result.getReceiverVpa() + " ₹" + result.getAmount());

		System.out.println("\n✅ Encrypt → Decrypt SUCCESS\n");
	}

	@Test
	void testTamperedCipherFails() throws Exception {

		System.out.println("🔹 Testing tampering...");

		PaymentInstruction p = new PaymentInstruction();
		p.setSenderVpa("alice@upi");
		p.setReceiverVpa("bob@upi");
		p.setAmount(BigDecimal.valueOf(500));
		p.setPinHash("hashed-pin");
		p.setSignedAt(System.currentTimeMillis());
		p.setNonce(UUID.randomUUID().toString());

		String cipher = crypto.encrypt(p, keyHolder.getPublicKey());

		// Tamper
		String tampered = cipher.substring(0, cipher.length() - 2) + "AA";

		System.out.println("⚠️ Original Cipher (first 30): " + cipher.substring(0, 30));
		System.out.println("⚠️ Tampered Cipher (first 30): " + tampered.substring(0, 30));

		// ASSERT failure
		Exception ex = assertThrows(Exception.class, () -> {
			crypto.decrypt(tampered);
		});

		assertNotNull(ex, "Exception should be thrown on tampering");

		System.out.println("✅ Tampering detected → Exception thrown: " + ex.getClass().getSimpleName() + "\n");
	}

	@Test
	void testHashConsistency() throws Exception {

		System.out.println("🔹 Testing hash consistency...");

		PaymentInstruction p = new PaymentInstruction();
		p.setSenderVpa("alice@upi");
		p.setReceiverVpa("bob@upi");
		p.setAmount(BigDecimal.valueOf(500));
		p.setPinHash("hashed-pin");
		p.setSignedAt(System.currentTimeMillis());
		p.setNonce(UUID.randomUUID().toString());

		String cipher = crypto.encrypt(p, keyHolder.getPublicKey());

		String h1 = crypto.hashCiphertext(cipher);
		String h2 = crypto.hashCiphertext(cipher);

		System.out.println("🔑 Hash1: " + h1);
		System.out.println("🔑 Hash2: " + h2);

		// ASSERT
		assertNotNull(h1);
		assertNotNull(h2);
		assertEquals(h1, h2, "Hashes should match for same ciphertext");

		System.out.println("✅ Hash is deterministic\n");
	}
}
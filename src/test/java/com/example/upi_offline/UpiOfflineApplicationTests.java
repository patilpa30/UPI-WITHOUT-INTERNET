package com.example.upi_offline;

import com.example.upi_offline.crypto.HybridCryptoService;
import com.example.upi_offline.crypto.ServerKeyHolder;
import com.example.upi_offline.model.MeshPacket;
import com.example.upi_offline.model.PaymentInstruction;

import com.example.upi_offline.service.IdempotencyService;
import com.example.upi_offline.service.VirtualDevice;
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

	@Autowired
	private IdempotencyService idempotencyService;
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
	@Test
	void testIdempotencyAndVirtualDeviceWithoutCodeChange() {
		System.out.println("=======================================================================");
		System.out.println("🚀 STARTING: Idempotency, VirtualDevice & Internet Bridge Test Flow");
		System.out.println("=======================================================================");

		// 1. Setup Simulated Objects (Offline Device, Bridge Device & Packet)
		System.out.println("📝 Step 1: Initializing dummy mesh devices and packet...");

		// Ek user jo bilkul offline hai
		VirtualDevice bobPhone = new VirtualDevice("bob-phone-001", false);

		// Ek user jo chalte-chalte internet zone mein aa gaya (Bridge)
		VirtualDevice charlieBridge = new VirtualDevice("charlie-bridge-002", true);

		MeshPacket samplePacket = new MeshPacket();
		samplePacket.setPacketId("TXN-MESH-99999");
		samplePacket.setCiphertext("encrypted_payment_instruction_payload");



		System.out.println("   [OK] Offline Device '" + bobPhone.getDeviceId() + "' ready.");
		System.out.println("   [OK] Internet Bridge Device '" + charlieBridge.getDeviceId() + "' ready.");
		System.out.println("   [OK] Packet initialized with ID: " + samplePacket.getPacketId());

		System.out.println("-----------------------------------------------------------------------");

		// 2. CONNECTIVITY CHECK: Internet status validation
		System.out.println("📡 Step 2: Validating network connectivity states...");

		assertFalse(bobPhone.isHasInternet(), "Assertion Failed: Bob should be offline!");
		assertTrue(charlieBridge.isHasInternet(), "Assertion Failed: Charlie should have internet!");

		System.out.println("   ✅ Connectivity verified: Bob is OFFLINE (Mesh Node), Charlie is ONLINE (Bridge Role).");

		System.out.println("-----------------------------------------------------------------------");

		// 3. SCENARIO A: First-time network ingestion (Unique Transaction)
		System.out.println("🔍 Step 3: Testing Central Idempotency with a brand new transaction...");
		boolean isUniqueFirstTime = idempotencyService.claim(samplePacket.getPacketId());

		System.out.println("   --> Central Service Response (Expected: true) -> " + isUniqueFirstTime);
		assertTrue(isUniqueFirstTime, "CRITICAL ERROR: New unique transaction hash failed to claim!");
		System.out.println("   ✅ Central check passed! Simulating offline device storage...");

		// Device accepts packet as it is unique
		if (isUniqueFirstTime) {
			bobPhone.hold(samplePacket);
			charlieBridge.hold(samplePacket); // Bridge also collects it from mesh
		}

		assertTrue(bobPhone.holds(samplePacket.getPacketId()));
		System.out.println("   ✅ Packet stored securely in offline node memory. Count: " + bobPhone.packetCount());

		System.out.println("-----------------------------------------------------------------------");

		// 4. SCENARIO B: Duplicate packet arrival on Central Infrastructure
		System.out.println("🔄 Step 4: Simulating the same packet hitting the Central Service again...");
		boolean isUniqueSecondTime = idempotencyService.claim(samplePacket.getPacketId());

		System.out.println("   --> Central Service Response (Expected: false) -> " + isUniqueSecondTime);
		assertFalse(isUniqueSecondTime, "CRITICAL ERROR: Duplicate transaction was accepted by Idempotency!");
		System.out.println("   ✅ Central system successfully blocked the duplicate transaction packet.");

		System.out.println("-----------------------------------------------------------------------");

		// 5. SCENARIO C: Peer-to-peer / Mesh level packet flooding safety check
		System.out.println("📡 Step 5: Testing independent device-level concurrency (Mesh Flooding Protection)...");
		int beforeDuplicateCount = bobPhone.packetCount();

		System.out.println("   --> Attempting to push duplicate packet to the device via putIfAbsent...");
		bobPhone.hold(samplePacket);

		int afterDuplicateCount = bobPhone.packetCount();
		assertEquals(beforeDuplicateCount, afterDuplicateCount, "Assertion Failed: Duplicate packet leaked into storage!");
		System.out.println("   ✅ Device local storage safely discarded the duplicate broadcast loop packet.");

		System.out.println("-----------------------------------------------------------------------");

		// 6. BRIDGE ROUTING SIMULATION: Check if bridge is ready to upload data to server
		System.out.println("🚀 Step 6: Simulating Internet Bridge synchronization condition...");

		if (charlieBridge.isHasInternet() && charlieBridge.packetCount() > 0) {
			System.out.println("   [BRIDGE TRIGGER] Device '" + charlieBridge.getDeviceId() + "' has internet connection!");
			System.out.println("   [SYNC] Forwarding " + charlieBridge.packetCount() + " offline packet(s) to BridgeIngestionService backend...");
			// Yahan future mein hamari BridgeIngestionService call hogi!
			System.out.println("   ✅ Sync Simulation Success!");
		} else {
			fail("Bridge routing simulation failed: Charlie has internet but couldn't trigger sync.");
		}

		System.out.println("=======================================================================");
		System.out.println("🎉 SUCCESS: All Idempotency, Internet Flags, and Mesh systems verified!");
		System.out.println("=======================================================================");
	}
}
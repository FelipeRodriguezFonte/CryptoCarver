package com.cryptocarver.ui;

import com.cryptocarver.crypto.HashOperations;
import com.cryptocarver.model.process.DryRunSummary;
import com.cryptocarver.model.process.FlowValue;
import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.ProcessDefinitionCodec;
import com.cryptocarver.model.process.ProcessEngine;
import com.cryptocarver.model.process.ProcessValidator;
import com.cryptocarver.model.process.Representation;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** A template is only worth having if it runs as it comes, also after saving it and opening it again. */
class ProcessTemplatesTest {
    @TestFactory Stream<DynamicTest> everyTemplateIsReadyToRunAndItsBlocksDoNotCoverEachOther() {
        return ProcessTemplates.all().stream().map(template -> DynamicTest.dynamicTest(template.name, () -> {
            ProcessDefinition opened = ProcessDefinitionCodec.deserialize(ProcessDefinitionCodec.serialize(template));
            DryRunSummary check = ProcessValidator.dryRun(opened);
            Map<String, String> problems = ProcessNotices.byBlock(check);
            boolean readsFile = opened.nodes.stream().anyMatch(node -> "FILE_INPUT".equals(node.type));
            assertEquals(readsFile ? java.util.Set.of("file") : java.util.Set.of(), problems.keySet(), problems.toString());
            for (ProcessDefinition.Node node : opened.nodes) {
                assertFalse(node.configuration.keySet().stream().anyMatch(key -> NodeCatalog.isSensitive(node.type, key)));
                for (ProcessDefinition.Node other : opened.nodes) {
                    if (node != other) assertFalse(ProcessBlockGeometry.collide(node, other), node.id + " covers " + other.id);
                }
            }
            for (ProcessDefinition.Connection connection : opened.connections) {
                ProcessDefinition.Node to = opened.nodes.stream().filter(node -> node.id.equals(connection.to)).findFirst().orElseThrow();
                assertTrue(ProcessBlockGeometry.ports(to).stream().anyMatch(port -> port.name().equals(connection.targetPort)),
                        connection.to + "." + connection.targetPort);
            }
        }));
    }

    @Test void aSignatureIsVerifiedWithTheSamePair() throws Exception {
        Map<String, FlowValue> results = ProcessEngine.execute(ProcessTemplates.signAndVerify());
        assertEquals("VALID", results.get("result").render());
        assertEquals(Representation.BASE64, results.get("signature").representation());

        ProcessDefinition altered = ProcessTemplates.signAndVerify();
        ProcessDefinition.Node other = new ProcessDefinition.Node("other", "CONSOLE_INPUT", "Other", 0, 0);
        other.configuration.put("value", "Another text");
        altered.nodes.add(other);
        altered.connections.stream().filter(connection -> "verify".equals(connection.to) && "payload".equals(connection.targetPort))
                .forEach(connection -> connection.from = "other");
        assertEquals("INVALID", ProcessEngine.execute(altered).get("result").render());
    }

    @Test void aKeyComesBackOutOfItsTr31Block() throws Exception {
        Map<String, FlowValue> results = ProcessEngine.execute(ProcessTemplates.tr31());
        assertEquals(HexFormat.of().withUpperCase().formatHex(results.get("key").bytes()), results.get("recovered").render().toUpperCase());
        assertTrue(results.get("block").render().startsWith("D"));
        assertTrue(results.get("fields").render().contains("Key Usage: D0"));
    }

    @Test void thePinComesBackOutOfItsBlock() throws Exception {
        Map<String, FlowValue> results = ProcessEngine.execute(ProcessTemplates.pinBlock());
        // 04 1234 FF FF FF FF FF xor 0000 111111111111: the twelve digits of the PAN before the check digit.
        assertEquals("041225EEEEEEEEEE", results.get("block").render());
        assertEquals("1234", results.get("recovered").render());
    }

    @Test void theCvvIsVerifiedWithTheSameKeys() throws Exception {
        Map<String, FlowValue> results = ProcessEngine.execute(ProcessTemplates.cvv());
        assertTrue(results.get("cvv").render().matches("\\d{3}"));
        assertEquals("true", results.get("result").render());
    }

    @Test void aFileGivesItsDigestInHex(@TempDir Path folder) throws Exception {
        Path file = Files.write(folder.resolve("data.bin"), new byte[] {0, 1, 2, (byte) 0xFF});
        ProcessDefinition template = ProcessTemplates.fileDigest();
        template.nodes.get(0).configuration.put("path", file.toString());
        assertEquals(HexFormat.of().withUpperCase().formatHex(HashOperations.calculateHash(Files.readAllBytes(file), "SHA-256")),
                ProcessEngine.execute(template).get("output").render());
    }

    @TestFactory Stream<DynamicTest> aGeneratedPairSignsAndVerifiesWithEveryKindOfKey() {
        return Stream.of(List.of("RSA", "SHA256withRSA"), List.of("RSA", "SHA512withRSAandMGF1"),
                List.of("ECDSA", "SHA256withECDSA"), List.of("EdDSA", "Ed25519")).map(kind ->
                DynamicTest.dynamicTest(kind.toString(), () -> {
                    ProcessDefinition process = with(kind.get(0), kind.get(1), kind.get(1));
                    assertEquals("VALID", ProcessEngine.execute(process).get("result").render());
                }));
    }

    @Test void aPublicKeyVerifiesToo(@TempDir Path folder) throws Exception {
        java.security.KeyPair pair = java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair();
        java.security.Signature signer = java.security.Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update("text".getBytes(StandardCharsets.UTF_8));
        ProcessDefinition process = new ProcessDefinition();
        process.nodes.add(file("data", Files.writeString(folder.resolve("data"), "text")));
        process.nodes.add(file("signature", Files.write(folder.resolve("signature"), signer.sign())));
        process.nodes.add(file("key", Files.write(folder.resolve("key"), pair.getPublic().getEncoded())));
        process.nodes.add(new ProcessDefinition.Node("verify", "VERIFY", "Verify", 0, 0));
        process.connections.add(new ProcessDefinition.Connection("data", "verify", "payload"));
        process.connections.add(new ProcessDefinition.Connection("signature", "verify", "signature"));
        process.connections.add(new ProcessDefinition.Connection("key", "verify", "key"));
        assertEquals("VALID", ProcessEngine.execute(process).get("verify").render());
    }

    @Test void aKeyOfAnotherKindIsSaidAndNotTakenForABadSignature() {
        Exception refused = assertThrows(Exception.class, () -> ProcessEngine.execute(with("RSA", "SHA256withRSA", "SHA256withECDSA")));
        assertTrue(refused.getMessage().contains("The connected key does not match the signature algorithm"), refused.getMessage());
    }

    private static ProcessDefinition.Node file(String id, Path path) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(id, "FILE_INPUT", id, 0, 0);
        node.configuration.put("path", path.toString());
        return node;
    }

    private static ProcessDefinition with(String pair, String signing, String verifying) {
        ProcessDefinition process = ProcessTemplates.signAndVerify();
        for (ProcessDefinition.Node node : process.nodes) {
            if ("keys".equals(node.id)) node.configuration.put("algorithm", pair);
            if ("sign".equals(node.id)) node.configuration.put("algorithm", signing);
            if ("verify".equals(node.id)) node.configuration.put("algorithm", verifying);
        }
        return process;
    }
}

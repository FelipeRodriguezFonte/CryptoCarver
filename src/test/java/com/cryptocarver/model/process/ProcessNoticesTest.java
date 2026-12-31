package com.cryptocarver.model.process;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** A simulation finds what would stop a run, and both say which block it is. */
class ProcessNoticesTest {
    @TempDir Path folder;

    private static ProcessDefinition.Node node(String id, String type, String... settings) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(id, type, id, 0, 0);
        node.configuration.putAll(NodeCatalog.defaultConfiguration(type));
        for (int index = 0; index < settings.length; index += 2) node.configuration.put(settings[index], settings[index + 1]);
        return node;
    }

    private static ProcessDefinition chain(ProcessDefinition.Node... nodes) {
        ProcessDefinition process = new ProcessDefinition();
        process.nodes.addAll(List.of(nodes));
        for (int index = 1; index < nodes.length; index++) {
            process.connections.add(new ProcessDefinition.Connection(nodes[index - 1].id, nodes[index].id));
        }
        return process;
    }

    private static StepValidationResult step(ProcessDefinition process, String id) {
        return ProcessValidator.validateSteps(process).stream().filter(step -> step.targetNodeId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void aFileBlockIsCheckedWithoutTouchingTheDisk() throws Exception {
        Path missing = folder.resolve("none.bin");
        Path existing = Files.writeString(folder.resolve("old.txt"), "old");
        assertEquals(StepValidationResult.Status.INCOMPLETE, step(chain(node("in", "FILE_INPUT")), "in").status());
        assertEquals("The file does not exist: " + missing,
                step(chain(node("in", "FILE_INPUT", "path", missing.toString())), "in").message());
        assertEquals("The path is a folder, not a file: " + folder,
                step(chain(node("in", "FILE_INPUT", "path", folder.toString())), "in").message());

        ProcessDefinition.Node text = node("text", "CONSOLE_INPUT", "value", "new");
        assertEquals("The file path is missing", step(chain(text, node("out", "FILE_OUTPUT")), "out").message());
        Path nowhere = folder.resolve("absent").resolve("x.bin");
        assertEquals("The folder does not exist: " + nowhere.getParent(),
                step(chain(text, node("out", "FILE_OUTPUT", "path", nowhere.toString())), "out").message());
        for (Path target : List.of(missing, existing)) {
            assertEquals(StepValidationResult.Status.READY,
                    step(chain(text, node("out", "FILE_OUTPUT", "path", target.toString())), "out").status());
        }
        assertFalse(Files.exists(missing));
        assertEquals("old", Files.readString(existing));
    }

    @Test
    void aKeyThatComesFromAnotherBlockIsNotMissing() {
        ProcessDefinition process = chain(node("text", "CONSOLE_INPUT", "value", "data"), node("cipher", "ENCRYPT"));
        process.connections.get(0).targetPort = "payload";
        assertEquals("Key is missing.", step(process, "cipher").message());
        process.nodes.add(node("key", "AES_KEY_GENERATE"));
        process.connections.add(new ProcessDefinition.Connection("key", "cipher", "key"));
        assertEquals(StepValidationResult.Status.READY, step(process, "cipher").status());
        process.connections.remove(1);
        assertEquals("Key is missing.", step(process, "cipher").message(), "the earlier connection leaves no trace");
    }

    @Test
    void formatsThatDoNotFitAreLocatedInTheBlockThatReceivesThem() {
        ProcessDefinition process = chain(node("a", "CONSOLE_INPUT", "value", "data"), node("hash", "HASH"), node("decode", "BASE64_DECODE"));
        assertEquals(StepValidationResult.Status.BLOCKED, step(process, "decode").status());
        ProcessNodeException failure = assertThrows(ProcessNodeException.class, () -> ProcessEngine.validate(process));
        assertEquals("decode", failure.nodeId());
    }

    @Test
    void emptyTextIsAWarningAndDoesNotStopTheProcess() {
        DryRunSummary summary = ProcessValidator.dryRun(chain(node("text", "CONSOLE_INPUT"), node("hash", "HASH")));
        assertEquals(1, summary.warningCount());
        assertEquals(0, summary.incompleteCount() + summary.blockedCount());
    }

    @Test
    void theBlockThatFailsIsNotAlsoSkipped() {
        List<NodeExecutionEvent> events = new ArrayList<>();
        ProcessDefinition process = chain(node("text", "CONSOLE_INPUT", "value", "zz"), node("decode", "HEX_DECODE"),
                node("hash", "HASH"), node("out", "CONSOLE_OUTPUT"));
        Exception failure = assertThrows(IllegalArgumentException.class, () -> ProcessEngine.execute(process,
                new ExecutionContext(FileWritePolicy.FAIL_IF_EXISTS, events::add)));
        assertEquals("The value is not valid hexadecimal", failure.getMessage());
        assertEquals(List.of("1 text SUCCESS", "2 decode ERROR", "3 hash SKIPPED", "4 out SKIPPED"), events.stream()
                .filter(event -> event.state() != NodeExecutionState.RUNNING)
                .map(event -> event.step() + " " + event.nodeId() + " " + event.state()).toList());
    }

    @Test
    void aBlockWithAnUnknownAlgorithmStillHasPorts() {
        ProcessDefinition.Node cipher = node("cipher", "ENCRYPT", "algorithm", "NO-SUCH");
        assertEquals(4, ProcessEngine.getHandlerFor("ENCRYPT").inputPorts(cipher).size());
        assertEquals("Unsupported encryption algorithm: NO-SUCH", step(chain(cipher), "cipher").message());
    }
}

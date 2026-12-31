package com.cryptocarver.ui;

import com.cryptocarver.model.process.ProcessDefinition;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextArea;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Tag("ui")
class ProcessTemplatesUITest {
    @BeforeAll static void startJavaFx() throws Exception { ProcessDesignerConnectionsClearUITest.startJavaFx(); }

    private static MenuButton menu(Scene scene) { return (MenuButton) scene.lookup("#presetsMenuButton"); }

    @Test void theMenuOffersEveryTemplateUnderItsName() throws Exception {
        ProcessDesignerConnectionsClearUITest.check((designer, scene) -> {
            List<String> loaded = new ArrayList<>();
            for (MenuItem item : menu(scene).getItems()) {
                if (item instanceof SeparatorMenuItem) continue;
                item.fire();
                assertEquals(item.getText(), designer.toDefinition().name);
                loaded.add(item.getText());
            }
            assertEquals(ProcessTemplates.all().stream().map(template -> template.name).toList(), loaded);
        });
    }

    @Test void undoBringsBackWhatATemplateReplaced() throws Exception {
        ProcessDesignerConnectionsClearUITest.check((designer, scene) -> {
            designer.handleClearCanvas();
            designer.handleAddHexEncode();
            designer.handleLoadTr31Preset();
            assertEquals(8, designer.nodes.size());
            designer.handleUndo();
            assertEquals(List.of("HEX_ENCODE"), designer.nodes.stream().map(node -> node.type).toList());
            designer.handleRedo();
            assertEquals(8, designer.nodes.size());
        });
    }

    @Test void theTemplateThatNeedsAFileSaysSoWithItsBlockOpen() throws Exception {
        ProcessDesignerConnectionsClearUITest.check((designer, scene) -> {
            TextArea output = (TextArea) scene.lookup("#executionOutputArea");
            designer.handleLoadFileDigestPreset();
            assertTrue(output.getText().contains("Choose the file") || output.getText().contains("Elige el archivo"), output.getText());
            assertNotNull(designer.getInspectorControl("path"));
            designer.handleLoadCvvPreset();
            assertFalse(output.getText().contains("Choose the file") || output.getText().contains("Elige el archivo"), output.getText());
        });
    }

    @Test void aGeneratedPairGoesToTheKeyOfVerify() {
        ProcessDefinition.Node pair = new ProcessDefinition.Node("pair", "KEYPAIR_GENERATE", "Pair", 0, 0);
        ProcessDefinition.Node verify = new ProcessDefinition.Node("verify", "VERIFY", "Verify", 0, 0);
        assertEquals("key", com.cryptocarver.model.process.PortSuggestion.best(pair,
                com.cryptocarver.model.process.Representation.BINARY, verify, java.util.Set.of()).name());
    }
}

package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import javafx.beans.DefaultProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The detail of a key token in rows, with the report as text one click away.
 *
 * <p>The area goes on holding the report as it is saved. It is what is seen when there are no rows to
 * draw: before the first analysis, or when what was read is not a token.</p>
 */
@DefaultProperty("written")
public final class IcsfDetailView extends VBox {
    private final ReportView rows = new ReportView();
    private final ScrollPane scroll = new ScrollPane(rows);
    private final CheckBox asText = new CheckBox();
    private final HBox tools = new HBox(asText);
    private final ObjectProperty<TextArea> written = new SimpleObjectProperty<>(this, "written");
    /** Held here because the service only keeps a weak reference. */
    private final Consumer<Locale> localeListener = locale -> name();

    public IcsfDetailView() {
        super(4);
        getStyleClass().add("icsf-detail");
        setMinWidth(0);
        tools.setAlignment(Pos.CENTER_RIGHT);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("icsf-detail-rows");
        asText.getStyleClass().add("result-as-text");
        asText.selectedProperty().addListener((observable, before, after) -> draw());
        getChildren().addAll(tools, scroll);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        written.addListener((observable, before, area) -> {
            getChildren().remove(before);
            if (area == null) return;
            VBox.setVgrow(area, Priority.ALWAYS);
            getChildren().add(area);
            draw();
        });
        name();
        I18nService.getInstance().addLocaleChangeListener(localeListener);
        draw();
    }

    public ObjectProperty<TextArea> writtenProperty() { return written; }

    public TextArea getWritten() { return written.get(); }

    public void setWritten(TextArea area) { written.set(area); }

    /** What the area says, in rows; none when it only has text to show. */
    void show(List<ReportText.Block> blocks) {
        rows.show(blocks);
        scroll.setVvalue(0);
        draw();
    }

    private void draw() {
        boolean read = !rows.getChildren().isEmpty();
        show(tools, read);
        show(scroll, read && !asText.isSelected());
        if (getWritten() != null) show(getWritten(), !read || asText.isSelected());
    }

    private void name() {
        I18nService i18n = I18nService.getInstance();
        asText.setText(i18n.text("resultCard.asText"));
        asText.setTooltip(new Tooltip(i18n.text("resultCard.asText.help")));
        asText.setAccessibleHelp(i18n.text("resultCard.asText.help"));
    }

    private static void show(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}

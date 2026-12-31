package com.cryptocarver.ui;

import com.cryptocarver.model.process.DryRunSummary;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.StepValidationResult;
import com.cryptocarver.model.process.StepValidationResult.Status;
import com.cryptocarver.service.ErrorWords;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Says which blocks of a process stop it and what each one needs, for a simulation and for a run that cannot start. */
final class ProcessNotices {
    private ProcessNotices() { }

    static List<StepValidationResult> problems(DryRunSummary summary) {
        return summary.stepValidations().stream()
                .filter(step -> step.status() == Status.BLOCKED || step.status() == Status.INCOMPLETE).toList();
    }

    /** Block to what is wrong with it, in English: it is translated where it is shown. */
    static Map<String, String> byBlock(DryRunSummary summary) {
        Map<String, String> found = new LinkedHashMap<>();
        problems(summary).forEach(step -> found.putIfAbsent(step.targetNodeId(), step.message()));
        return found;
    }

    static String report(ProcessDefinition definition, DryRunSummary summary, boolean simulated,
                         ProcessExecutionCoordinator.TextFormatter text) {
        List<StepValidationResult> problems = problems(summary);
        StringBuilder report = new StringBuilder(text.format(simulated ? "module.process.dryHeading" : "module.process.notRun")).append('\n');
        if (problems.isEmpty()) report.append('\n').append(text.format("module.process.dryReady")).append('\n');
        list(report, text.format("module.process.dryProblems"), problems, definition, text);
        list(report, text.format("module.process.dryWarnings"), summary.stepValidations().stream()
                .filter(step -> step.status() == Status.WARNING).toList(), definition, text);
        if (!simulated || !problems.isEmpty()) return report.toString();

        report.append('\n').append(text.format("module.process.dryOrder")).append('\n');
        int step = 1;
        for (String id : summary.executionOrder()) {
            report.append("  ").append(step++).append(". ").append(name(definition, id, text)).append('\n');
        }
        if (!definition.connections.isEmpty()) {
            report.append('\n').append(text.format("module.process.dryConnections")).append('\n');
            for (ProcessDefinition.Connection connection : definition.connections) {
                report.append("  ").append(name(definition, connection.from, text)).append(" → ")
                        .append(name(definition, connection.to, text)).append('\n');
            }
        }
        return report.toString();
    }

    private static void list(StringBuilder report, String heading, List<StepValidationResult> steps,
                             ProcessDefinition definition, ProcessExecutionCoordinator.TextFormatter text) {
        if (steps.isEmpty()) return;
        report.append('\n').append(heading).append('\n');
        for (StepValidationResult step : steps) {
            report.append("  • ").append(name(definition, step.targetNodeId(), text)).append(": ")
                    .append(ErrorWords.localize(step.message())).append('\n');
        }
    }

    /** What the canvas calls a block; what is wrong with the whole process has no block. */
    static String name(ProcessDefinition definition, String id, ProcessExecutionCoordinator.TextFormatter text) {
        return definition.nodes.stream().filter(node -> node.id != null && node.id.equals(id)).findFirst()
                .map(node -> node.label == null || node.label.isBlank() ? node.type : node.label.replace("\n", " "))
                .orElseGet(() -> text.format("module.process.whole"));
    }
}

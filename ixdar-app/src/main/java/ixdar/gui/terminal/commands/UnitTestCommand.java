package ixdar.gui.terminal.commands;

import java.nio.file.Path;

import ixdar.annotations.command.CommandAnnotation;
import ixdar.annotations.command.Subsystem;
import ixdar.geometry.tsp.PointSetPath;
import ixdar.gui.terminal.Terminal;
import ixdar.platform.Platforms;

@CommandAnnotation(id = "ut", acts = Subsystem.FILES)
public class UnitTestCommand extends TerminalCommand {

    public static String cmd = "ut";

    @Override
    public String fullName() {
        return "unittest";
    }

    @Override
    public String shortName() {
        return cmd;
    }

    @Override
    public String desc() {
        return "write a test to check if ixdar can find the smallest known length";
    }

    @Override
    public String usage() {
        return "usage: ut|unittest";
    }

    @Override
    public int argLength() {
        return 0;
    }

    @Override
    public String[] run(String[] args, int startIdx, Terminal terminal) {
        String template = "package unit.subgraphs;\n" +
                "import org.junit.jupiter.api.Test;\n" +
                "import org.junit.jupiter.api.parallel.Execution;\n" +
                "import org.junit.jupiter.api.parallel.ExecutionMode;\n" +
                "@Execution(ExecutionMode.CONCURRENT)\n" +
                "public class %s {\n\n";
        String testItem = "\t@Test\n" + "\tpublic void test_%s() {\n"
                + "\t\tSubGraphs.testMethod(\"%s\");\n" + "\t}\n\n";
        Path dir = Path.of(terminal.directory);
        String dirName = dir.getFileName().toString();
        String testName = dirName.substring(0, 1).toUpperCase() + dirName.substring(1) + "Test";
        template = String.format(template, testName);
        Path[] solutions = Platforms.files().entries(Path.of(terminal.directory));
        for (int i = 0; i < solutions.length; i++) {
            Path f = solutions[i];
            String fileName = f.getFileName().toString().replace(".ix", "");
            template += String.format(testItem, fileName.replace("-", "_"), fileName);
        }
        template += "}";
        PointSetPath.writeSubGraphTest(testName + ".java", template);
        return new String[] { "cd " };

    }
}

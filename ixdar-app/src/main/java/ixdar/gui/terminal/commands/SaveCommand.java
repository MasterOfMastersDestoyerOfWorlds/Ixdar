package ixdar.gui.terminal.commands;

import java.io.IOException;
import java.nio.file.Path;

import ixdar.geometry.tsp.PointSetPath;
import ixdar.annotations.command.CommandAnnotation;
import ixdar.annotations.command.Subsystem;
import ixdar.gui.terminal.Terminal;
import ixdar.platform.Platforms;

@CommandAnnotation(id = "sv", acts = Subsystem.FILES)
public class SaveCommand extends TerminalCommand {
    public static String cmd = "sv";

    @Override
    public String fullName() {
        return "save";
    }

    @Override
    public String shortName() {
        return cmd;
    }

    @Override
    public String desc() {
        return "save the temporary changes to a new file and folder";
    }

    @Override
    public String usage() {
        return "usage: sv|save [name of new file(filename)]";
    }

    @Override
    public int argLength() {
        return 1;
    }

    @Override
    public String[] run(String[] args, int startIdx, Terminal terminal) {
        String newFileName = args[startIdx];
        Path newFile = PointSetPath.solutionPath(newFileName);
        try {
            Platforms.files().createIfAbsent(newFile);
        } catch (IOException e) {
            terminal.error("could not save file: " + newFileName);
            return null;
        }

        return new String[] { "ld " + newFileName };
    }
}

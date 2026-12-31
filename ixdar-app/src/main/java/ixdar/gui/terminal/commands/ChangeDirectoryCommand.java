package ixdar.gui.terminal.commands;

import java.nio.file.Path;

import ixdar.annotations.command.CommandAnnotation;
import ixdar.annotations.command.Subsystem;
import ixdar.gui.terminal.Terminal;
import ixdar.platform.Platforms;

@CommandAnnotation(id = "cd", acts = Subsystem.TERMINAL)
public class ChangeDirectoryCommand extends TerminalCommand {
    public static final String LS = "ls";

    public static String cmd = "cd";

    @Override
    public String fullName() {
        return "changedirectory";
    }

    @Override
    public String shortName() {
        return cmd;
    }

    @Override
    public String desc() {
        return "change the current working directory";
    }

    @Override
    public String usage() {
        return "usage: cd|changedirectory [directory name]";
    }

    @Override
    public int argLength() {
        return 1;
    }

    @Override
    public String[] run(String[] args, int startIdx, Terminal terminal) {
        if (args[startIdx].equals("../")) {
            Path parent = Path.of(terminal.directory).getParent();
            if (parent != null) {
                terminal.directory = parent.toString();
            }
            return new String[] { LS };
        }
        Path newDir = Path.of(terminal.directory, args[startIdx]);
        String dirLoc = newDir.toString();
        if (Platforms.files().exists(newDir) && Platforms.files().isDirectory(newDir)) {
            terminal.directory = dirLoc;
            return new String[] { LS };
        }
        terminal.error("directory not found: " + dirLoc);
        return null;

    }
}

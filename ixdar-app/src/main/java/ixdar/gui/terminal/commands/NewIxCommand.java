package ixdar.gui.terminal.commands;

import java.io.IOException;
import java.nio.file.Path;

import ixdar.annotations.command.CommandAnnotation;
import ixdar.annotations.command.Subsystem;
import ixdar.gui.terminal.Terminal;
import ixdar.gui.terminal.TerminalParseException;
import ixdar.platform.Platforms;
import ixdar.scenes.main.MainScene;

/**
 * Terminal command {@code nw}/{@code newix} that creates a new blank {@code .ix} file
 * (no points, fresh directory) and activates it on {@link MainScene}.
 */
@CommandAnnotation(id = "nw", acts = Subsystem.FILES)
public class NewIxCommand extends TerminalCommand {

    public static String cmd = "nw";

    /**
     * Full command word: {@code "newix"}.
     *
     * @return fully-qualified command name used at the prompt
     */
    @Override
    public String fullName() {
        return "newix";
    }

    /**
     * Short alias for the command: {@code "nw"}.
     *
     * @return short command name used at the prompt
     */
    @Override
    public String shortName() {
        return cmd;
    }

    /**
     * One-line description shown in help output.
     *
     * @return human-readable summary of the command
     */
    @Override
    public String desc() {
        return "creates a new blank ixdar file with no points and a new directory";
    }

    /**
     * Usage hint displayed when the command is mis-invoked or {@code -h} is passed.
     *
     * @return usage string
     */
    @Override
    public String usage() {
        return "usage: nw|newix [base filename of new file(filename)]";
    }

    /**
     * Exact number of trailing arguments expected: a single base filename.
     *
     * @return {@code 1}
     */
    @Override
    public int argLength() {
        return 1;
    }

    /**
     * Refresh the test-file cache for {@code fileName}, then {@link MainScene#open} the new file
     * in an editor that replaces the current scene from the next frame.
     *
     * @param fileName base filename for the new {@code .ix} file
     * @throws TerminalParseException if scene initialisation fails with an {@link java.io.IOException}
     */
    public static void run(String fileName) throws TerminalParseException {
        Platforms.get().rememberOpenedFile(fileName);
        try {
            MainScene.open(fileName);
        } catch (IOException e) {
            throw new TerminalParseException(e.getMessage());
        }

    }

    /**
     * Resolve the target file under {@code terminal.directory}, invoke {@link #run(String)}
     * on it when it exists, and return {@code "ls "} as the next-suggested command. Reports
     * an error to the terminal if the path is missing or loading fails.
     *
     * @param args full tokenised command line
     * @param startIdx index of the filename argument in {@code args}
     * @param terminal dispatching terminal (used for directory context and error reporting)
     * @return follow-up suggestion array, or {@code null} on failure
     */
    @Override
    public String[] run(String[] args, int startIdx, Terminal terminal) {
        String fileName = args[startIdx];
        Path newDir = Path.of(terminal.directory, fileName);
        String dirLoc = newDir.toString();
        if (Platforms.files().exists(newDir) && Platforms.files().isRegularFile(newDir)) {
            try {
                run(fileName);
                return new String[] { "ls " };
            } catch (TerminalParseException e) {
                terminal.error(e.message);
                return null;
            }
        }
        terminal.error("file not found: " + dirLoc);

        return null;
    }
}

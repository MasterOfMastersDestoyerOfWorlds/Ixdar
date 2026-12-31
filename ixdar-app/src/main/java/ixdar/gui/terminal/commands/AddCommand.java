package ixdar.gui.terminal.commands;

import java.io.IOException;

import ixdar.annotations.command.CommandAnnotation;
import ixdar.annotations.command.Subsystem;
import ixdar.gui.terminal.TerminalParseException;
import ixdar.geometry.tsp.PointSetPath;
import ixdar.geometry.tsp.input.PointCollection;
import ixdar.gui.terminal.Terminal;

@CommandAnnotation(id = "add", acts = {Subsystem.FILES, Subsystem.KNOT})
public class AddCommand extends TerminalCommand {

    public static String cmd = "add";

    @Override
    public String fullName() {
        return cmd;
    }

    @Override
    public String shortName() {
        return cmd;
    }

    @Override
    public String desc() {
        return "add a point or set of points to the current file";
    }

    @Override
    public String usage() {
        return "usage: add [object type(triangle|circle|arc|point|line)] [args]";
    }

    @Override
    public int argLength() {
        return -1;
    }

    @Override
    public String[] run(String[] args, int startIdx, Terminal terminal) {
        PointSetPath pointSetPath = terminal.dataset(Subsystem.KNOT);
        PointCollection pc = null;
        String objectName = args[startIdx];
        try {
            for (PointCollection collection : Terminal.pointCollectionList) {
                if (collection.options().contains(objectName)) {
                    pc = collection.parseCollection(args, startIdx + 1);
                    break;
                }
            }
        } catch (TerminalParseException e) {
            terminal.error(e.getMessage());
        }
        if (pc != null) {
            try {
                PointSetPath.appendComment(pointSetPath.tempFile, pc.toFileString());
            } catch (IOException failure) {
                terminal.error(failure.getMessage());
                return null;
            }
            return new String[] { "add " + pc.shortName() };
        }
        return null;
    }
}

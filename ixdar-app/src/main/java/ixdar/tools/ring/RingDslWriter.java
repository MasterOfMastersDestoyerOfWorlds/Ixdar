package ixdar.tools.ring;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.joml.Vector3f;

import ixdar.geometry.mesh.data.bundle.EdgeMarks;
import ixdar.geometry.mesh.data.labels.MeshLabels;
import ixdar.geometry.mesh.data.paths.spline.SurfaceWaypoints;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.geometry.mesh.data.rings.RingSegmentMode;
import ixdar.nodegraph.api.MeshNode;
import ixdar.nodegraph.api.OutputPort;
import ixdar.nodegraph.api.PortType;
import ixdar.nodegraph.nodes.data.LabelRegionNode;
import ixdar.nodegraph.nodes.data.SurfaceCreasesNode;
import ixdar.nodegraph.nodes.data.SurfaceMetricNode;
import ixdar.nodegraph.nodes.selection.SplineCutNode;
import ixdar.nodegraph.nodes.selection.SplineRingNode;
import ixdar.nodegraph.runtime.NodeGraphRuntime;
import ixdar.nodegraph.syntax.PythonParser;
import ixdar.platform.Platforms;

/**
 * Appends a ring to a working DSL graph as one statement carrying its surface points, so reloading
 * the file re-evaluates the same ring. Every minted id is {@code ring_NN}, one past the highest
 * number the file already carries, which only keeps ids unique; the overlay numbers by position.
 */
public final class RingDslWriter {

    public static final String STATEMENT_ID_PREFIX = "ring_";

    public static final String DEFAULT_UPSTREAM_PORT = "geometry";

    public static final String LINE_BREAK = "\n";

    public static final String POINTS_ARGUMENT = "points=\"";

    public static final String NORMAL_ARGUMENT = "normal=\"";

    public static final String LABEL_ARGUMENT = "label";

    public static final String SPLINE_RING_NODE = "spline_ring";

    public static final String SURFACE_METRIC_NODE = "surface_metric";

    public static final String METRIC_STATEMENT_ID = "surface";

    public static final String MODE_ARGUMENT = "mode=\"";

    public static final String SURFACE_CREASES_NODE = "surface_creases";

    public static final String CREASES_STATEMENT_ID = "creases";

    public static final Set<String> METRIC_RING_NODES =
            Set.of(SPLINE_RING_NODE, SplineCutNode.NODE_ID);

    public static final Set<String> MESH_PRESERVING_RING_NODES =
            Set.of(SPLINE_RING_NODE, SplineCutNode.NODE_ID, "loop_through_points",
                    LabelRegionNode.NODE_ID);

    public static final String LABEL_STATEMENT_PREFIX = "label_";

    public static final String NO_UPSTREAM =
            "the working graph has no statement for the ring to read its geometry from";

    private static final int RING_NUMBER_DIGIT_CEILING = 9;

    private RingDslWriter() {
    }

    /**
     * The DSL source with one more ring statement, chained onto the graph's last statement.
     *
     * @param dslSource     working graph the ring is added to
     * @param waypoints     ring waypoints
     * @param waypointCount waypoints to write from the front of the list
     * @param tighten       whether the written statement tightens the ring with FlipOut
     * @param pin           whether the written statement holds the ring on its waypoints
     * @throws IllegalArgumentException when the source holds no statement to chain onto, or when
     *                                  the id the ring would take is already bound
     * @return the source with the statement and a trailing newline appended
     */
    public static String append(String dslSource, List<Vector3f> waypoints, int waypointCount,
            boolean tighten, boolean pin) {
        List<PythonParser.ParsedNode> statements = upstreamStatements(dslSource);
        String id = mintRingId(statements, dslSource, List.of());
        return appended(dslSource, statement(id, lastGeometry(statements), waypoints,
                waypointCount, tighten, pin));
    }

    /**
     * The DSL source with one more spline ring appended, chained onto the graph's last statement.
     *
     * @param dslSource   working graph the ring is added to
     * @param anchors     spline anchors
     * @param anchorCount anchors to write from the front of the list
     * @throws IllegalArgumentException when the source holds no statement to chain onto, or when
     *                                  the id the ring would take is already bound
     * @return the source with the statement and a trailing newline appended
     */
    public static String appendSpline(String dslSource, List<Vector3f> anchors, int anchorCount) {
        return appendSpline(dslSource, anchors, anchorCount, List.of());
    }

    /**
     * The DSL source with one more spline ring appended, its id also clear of the ring labels a
     * running graph produced without naming them in the text.
     *
     * @param dslSource   working graph the ring is added to
     * @param anchors     spline anchors
     * @param anchorCount anchors to write from the front of the list
     * @param liveLabels  ring labels the running graph holds that the text may not name
     * @throws IllegalArgumentException when the source holds no statement to chain onto, or when
     *                                  the id the ring would take is already bound
     * @return the source with the statement and a trailing newline appended
     */
    public static String appendSpline(String dslSource, List<Vector3f> anchors, int anchorCount,
            Collection<String> liveLabels) {
        return appendSpline(dslSource, anchors, anchorCount, null, liveLabels);
    }

    /**
     * The DSL source with one more spline ring appended through its authored anchors and the base
     * normal its plane leans toward, its id clear of the running graph's ring labels.
     *
     * @param dslSource   working graph the ring is added to
     * @param anchors     authored anchors
     * @param anchorCount anchors to write from the front of the list
     * @param baseNormal  the ring's base normal, or {@code null} to write none
     * @param liveLabels  ring labels the running graph holds that the text may not name
     * @throws IllegalArgumentException when the source holds no statement to chain onto, or when
     *                                  the id the ring would take is already bound
     * @return the source with the statement and a trailing newline appended
     */
    public static String appendSpline(String dslSource, List<Vector3f> anchors, int anchorCount,
            Vector3f baseNormal, Collection<String> liveLabels) {
        List<PythonParser.ParsedNode> statements = upstreamStatements(dslSource);
        String id = mintRingId(statements, dslSource, liveLabels);
        return appended(dslSource, splineStatement(id, lastGeometry(statements), anchors,
                anchorCount, baseNormal));
    }

    /**
     * The DSL source with one more bisector appended under a given id, chained onto the graph's
     * last statement, which puts it after every wall already written.
     *
     * @param dslSource   working graph the bisector is added to
     * @param id          statement id and label to bind it to, unbound in the source
     * @param anchors       the bisector's anchors, end to end
     * @param anchorCount   anchors to write from the front of the list
     * @param ends          labels of the walls the first and the last anchor sit on
     * @param stretchPoints for a stretch of a closed ring, its four stretch points as
     *                      {@link SplineCutNode#STRETCH} reads them; {@code null} for none
     * @throws IllegalArgumentException when the source holds no statement to chain onto
     * @return the source with the statement and a trailing newline appended
     */
    public static String appendBisector(String dslSource, String id, List<Vector3f> anchors,
            int anchorCount, String[] ends, PackedPoints stretchPoints) {
        return appended(dslSource, id + " = " + SplineCutNode.NODE_ID + "(geometry="
                + lastGeometry(upstreamStatements(dslSource)) + ", " + POINTS_ARGUMENT
                + SurfaceWaypoints.format(anchors, anchorCount) + "\", "
                + SplineCutNode.ENDS.name + "=\"" + EdgeMarks.formatLabels(ends) + "\", "
                + (stretchPoints == null ? "" : SplineCutNode.STRETCH.name + "=\""
                        + SurfaceWaypoints.format(stretchPoints, SplineCutNode.STRETCH_POINTS)
                        + "\", ")
                + "label=\"" + id + "\")");
    }

    /**
     * The statement id the next ring appended to a graph will take.
     *
     * @param dslSource working graph the ring would be added to
     * @throws IllegalArgumentException when the graph binds an id twice, or already binds the id
     * @return the id, {@code ring_} followed by a two-digit number
     */
    public static String nextRingId(String dslSource) {
        return nextRingId(dslSource, List.of());
    }

    /**
     * The statement id the next ring appended to a graph will take, clear of the ring labels a
     * running graph holds without naming them in the text.
     *
     * @param dslSource  working graph the ring would be added to
     * @param liveLabels ring labels the running graph holds that the text may not name
     * @throws IllegalArgumentException when the graph binds an id twice, or already binds the id
     * @return the id, {@code ring_} followed by a two-digit number
     */
    public static String nextRingId(String dslSource, Collection<String> liveLabels) {
        return mintRingId(PythonParser.parse(dslSource), dslSource, liveLabels);
    }

    /**
     * The statement text {@link #append} or {@link #appendSpline} added, for echoing what a save
     * wrote without assuming the appended source is longer than the source it came from.
     *
     * @param dslSource source the statement was appended to
     * @param updated   what the writer returned for that source
     * @return the appended statement, trimmed of its surrounding whitespace
     */
    public static String appendedStatement(String dslSource, String updated) {
        return updated.substring(dslSource.stripTrailing().length()).trim();
    }

    /**
     * The DSL source with one ring statement's points replaced, for an edit that moves a ring the
     * file already holds. Only the {@code points=} argument changes: the id, the label, every
     * other argument and any trailing comment survive.
     *
     * @param dslSource   working graph holding the statement
     * @param id          statement id to rewrite
     * @param packedXyz   the ring's new anchors as packed xyz
     * @param anchorCount anchors to write from the front of the array
     * @throws IllegalArgumentException when no line, or more than one line, binds that id, or when
     *                                  the line carries no points argument
     * @return the source with that one argument rewritten
     */
    public static String replaceSpline(String dslSource, String id, List<Vector3f> packedXyz,
            int anchorCount) {
        return replaceSpline(dslSource, id, packedXyz, anchorCount, null);
    }

    /**
     * The DSL source with one spline ring's authored anchors and base normal replaced in place,
     * the {@code normal=} argument added after {@code points=} when the line has none.
     *
     * @param dslSource   working graph holding the statement
     * @param id          statement id to rewrite
     * @param packedXyz   the ring's authored anchors as packed xyz
     * @param anchorCount anchors to write from the front of the array
     * @param baseNormal  the ring's base normal as packed xyz, or {@code null} to leave it alone
     * @throws IllegalArgumentException when no line, or more than one line, binds that id, or when
     *                                  the line carries no points argument
     * @return the source with those arguments rewritten
     */
    public static String replaceSpline(String dslSource, String id, List<Vector3f> packedXyz,
            int anchorCount, Vector3f baseNormal) {
        String[] lines = dslSource.split(LINE_BREAK, -1);
        int target = bindingLine(lines, id);
        int opening = lines[target].indexOf(POINTS_ARGUMENT);
        int start = opening < 0 ? -1 : opening + POINTS_ARGUMENT.length();
        int closing = start < 0 ? -1 : lines[target].indexOf('"', start);
        if (closing < 0) {
            throw new IllegalArgumentException("statement " + id
                    + " carries no points argument for the moved ring to be written into");
        }
        lines[target] = lines[target].substring(0, start)
                + SurfaceWaypoints.format(packedXyz, anchorCount)
                + lines[target].substring(closing);
        if (baseNormal != null) {
            String normal = SurfaceWaypoints.format(baseNormal);
            int normalOpening = lines[target].indexOf(NORMAL_ARGUMENT);
            if (normalOpening < 0) {
                int pointsEnd = lines[target].indexOf('"', start) + 1;
                lines[target] = lines[target].substring(0, pointsEnd) + ", " + NORMAL_ARGUMENT
                        + normal + "\"" + lines[target].substring(pointsEnd);
            } else {
                int normalStart = normalOpening + NORMAL_ARGUMENT.length();
                lines[target] = lines[target].substring(0, normalStart) + normal
                        + lines[target].substring(lines[target].indexOf('"', normalStart));
            }
        }
        return String.join(LINE_BREAK, lines);
    }

    /**
     * The DSL source without one statement, its readers rewired to read their geometry from the
     * statement it read from, so deleting a ring in the middle of a chain keeps the rest.
     *
     * @param dslSource working graph holding the statement
     * @param id        statement id to remove
     * @throws IllegalArgumentException when no line, or more than one line, binds that id, or when
     *                                  another statement reads an output the removal cannot rewire
     * @return the source with that line gone
     */
    public static String remove(String dslSource, String id) {
        return replace(dslSource, id, List.of(), null);
    }

    /**
     * The DSL source with one statement's line replaced by a chain of statements, the readers of
     * its geometry rewired to read the chain's output instead.
     *
     * @param dslSource       working graph holding the statement
     * @param id              statement id to replace
     * @param replacement     statement lines to put in its place, in chain order; may be empty
     * @param outputReference {@code node.port} the readers read afterwards, or {@code null} for the
     *                        replaced statement's own geometry input
     * @throws IllegalArgumentException when no line, or more than one line, binds that id, or when
     *                                  another statement reads an output that nothing produces
     *                                  afterwards
     * @return the source with that line replaced
     */
    public static String replace(String dslSource, String id, List<String> replacement,
            String outputReference) {
        String[] lines = dslSource.split(LINE_BREAK, -1);
        int target = bindingLine(lines, id);
        PythonParser.ParsedNode replaced = null;
        for (PythonParser.ParsedNode statement : PythonParser.parse(dslSource)) {
            replaced = statement.id.equals(id) ? statement : replaced;
        }
        String rewiredTo = outputReference != null ? outputReference : geometryInput(replaced);
        String passedThrough = replaced == null ? null : id + "." + geometryPort(replaced.type);
        boolean stillBound = false;
        for (String statement : replacement) {
            stillBound |= binds(statement, id);
        }
        List<String> kept = new ArrayList<>();
        for (int line = 0; line < lines.length; line++) {
            if (line == target) {
                kept.addAll(replacement);
                continue;
            }
            String text = rewired(lines[line], passedThrough, rewiredTo);
            if (!stillBound && tokenIndex(text, id + ".", 0) >= 0) {
                throw new IllegalArgumentException("line " + (line + 1) + " reads an output of "
                        + id + " that nothing else produces, so " + id + " was not removed");
            }
            kept.add(text);
        }
        return String.join(LINE_BREAK, kept);
    }

    /**
     * The DSL source with every spline ring and bisector wired to its {@code surface_metric}, made
     * when missing, and every crease-mode ring and bisector to that surface's
     * {@code surface_creases}.
     *
     * @param dslSource working graph
     * @throws IllegalArgumentException when a statement the wiring rewrites is bound twice
     * @return the wired source, or the source itself when every such ring is already wired
     */
    public static String wireRingInputs(String dslSource) {
        List<PythonParser.ParsedNode> statements = PythonParser.parse(dslSource);
        Set<String> bound = new HashSet<>();
        Map<String, String> creasesIdBySurface = new HashMap<>();
        for (PythonParser.ParsedNode statement : statements) {
            bound.add(statement.id);
            if (SURFACE_CREASES_NODE.equals(statement.type) && geometryInput(statement) != null) {
                creasesIdBySurface.putIfAbsent(geometryInput(statement), statement.id);
            }
        }
        List<String> lines = new ArrayList<>(List.of(dslSource.split(LINE_BREAK, -1)));
        Map<String, String> metricIdByStatement = new HashMap<>();
        for (PythonParser.ParsedNode statement : statements) {
            if (SURFACE_METRIC_NODE.equals(statement.type)) {
                metricIdByStatement.put(statement.id, statement.id);
                continue;
            }
            if (!MESH_PRESERVING_RING_NODES.contains(statement.type)) {
                continue;
            }
            String upstream = geometryInput(statement);
            String metricId = statement.arguments.get(DEFAULT_UPSTREAM_PORT)
                    instanceof PythonParser.NodeReference reference
                    && DEFAULT_UPSTREAM_PORT.equals(reference.portName)
                    ? metricIdByStatement.get(reference.nodeId) : null;
            if (statement.arguments.get(SplineRingNode.METRIC.name)
                    instanceof PythonParser.NodeReference wired) {
                metricId = wired.nodeId;
            } else if (METRIC_RING_NODES.contains(statement.type) && upstream != null) {
                int target = bindingLine(lines.toArray(new String[0]), statement.id);
                if (metricId == null) {
                    metricId = METRIC_STATEMENT_ID;
                    for (int suffix = 2; bound.contains(metricId); suffix++) {
                        metricId = METRIC_STATEMENT_ID + "_" + suffix;
                    }
                    bound.add(metricId);
                    upstream = metricId + "." + SurfaceMetricNode.GEOMETRY_OUT.name;
                    lines.set(target, rewired(lines.get(target), geometryInput(statement),
                            upstream));
                    lines.add(target, metricId + " = " + SURFACE_METRIC_NODE + "(geometry="
                            + geometryInput(statement) + ")");
                    target++;
                }
                String geometryArgument = DEFAULT_UPSTREAM_PORT + "=" + upstream;
                int at = tokenIndex(lines.get(target), geometryArgument, 0);
                if (at < 0) {
                    throw new IllegalArgumentException("statement " + statement.id
                            + " does not spell its input as " + geometryArgument
                            + ", so its metric could not be wired");
                }
                int end = at + geometryArgument.length();
                lines.set(target, lines.get(target).substring(0, end) + ", "
                        + SplineRingNode.METRIC.name + "=" + metricId + "."
                        + SurfaceMetricNode.METRIC.name + lines.get(target).substring(end));
            }
            if (metricId != null) {
                metricIdByStatement.put(statement.id, metricId);
            }
            Object mode = statement.arguments.get(SplineRingNode.MODE.name);
            if (metricId == null || !METRIC_RING_NODES.contains(statement.type)
                    || statement.arguments.get(SplineRingNode.CREASES.name)
                            instanceof PythonParser.NodeReference
                    || RingSegmentMode.named(mode instanceof String text ? text : null)
                            != RingSegmentMode.CREASE) {
                continue;
            }
            String surface = metricId + "." + SurfaceMetricNode.GEOMETRY_OUT.name;
            String creasesId = creasesIdBySurface.get(surface);
            if (creasesId == null) {
                creasesId = CREASES_STATEMENT_ID;
                for (int suffix = 2; bound.contains(creasesId); suffix++) {
                    creasesId = CREASES_STATEMENT_ID + "_" + suffix;
                }
                bound.add(creasesId);
                creasesIdBySurface.put(surface, creasesId);
                lines.add(bindingLine(lines.toArray(new String[0]), metricId) + 1, creasesId
                        + " = " + SURFACE_CREASES_NODE + "(" + SurfaceCreasesNode.GEOMETRY.name
                        + "=" + surface + ")");
            }
            int target = bindingLine(lines.toArray(new String[0]), statement.id);
            String metricArgument = SplineRingNode.METRIC.name + "=" + metricId + "."
                    + SurfaceMetricNode.METRIC.name;
            int at = tokenIndex(lines.get(target), metricArgument, 0);
            if (at < 0) {
                throw new IllegalArgumentException("statement " + statement.id
                        + " does not spell its metric as " + metricArgument
                        + ", so its creases could not be wired");
            }
            int end = at + metricArgument.length();
            lines.set(target, lines.get(target).substring(0, end) + ", "
                    + SplineRingNode.CREASES.name + "=" + creasesId + "."
                    + SurfaceCreasesNode.CREASES.name + lines.get(target).substring(end));
        }
        return String.join(LINE_BREAK, lines);
    }

    /**
     * The DSL source with one spline ring's or bisector's segment mode written in place:
     * {@code mode=} after its anchors and normal, or dropped for the geodesic mode, the default.
     *
     * @param dslSource working graph holding the statement
     * @param id        statement id to rewrite
     * @param mode      the ring's segment mode
     * @throws IllegalArgumentException when no line, or more than one line, binds that id, or when
     *                                  the line carries no points argument
     * @return the source with that one argument written
     */
    public static String withMode(String dslSource, String id, RingSegmentMode mode) {
        String[] lines = dslSource.split(LINE_BREAK, -1);
        int target = bindingLine(lines, id);
        String line = lines[target];
        int opening = tokenIndex(line, MODE_ARGUMENT, 0);
        if (opening >= 0) {
            line = withoutArgument(line, opening,
                    line.indexOf('"', opening + MODE_ARGUMENT.length()) + 1);
        }
        String creasesArgument = SplineRingNode.CREASES.name + "=";
        int creases = mode == RingSegmentMode.GEODESIC ? tokenIndex(line, creasesArgument, 0) : -1;
        if (creases >= 0) {
            int end = creases + creasesArgument.length();
            while (end < line.length() && line.charAt(end) != ',' && line.charAt(end) != ')') {
                end++;
            }
            line = withoutArgument(line, creases, end);
        }
        if (mode != RingSegmentMode.GEODESIC) {
            int argument = Math.max(line.indexOf(NORMAL_ARGUMENT), line.indexOf(POINTS_ARGUMENT));
            if (argument < 0) {
                throw new IllegalArgumentException("statement " + id
                        + " carries no points argument to write its mode after");
            }
            int end = line.indexOf('"', line.indexOf('"', argument) + 1) + 1;
            line = line.substring(0, end) + ", " + MODE_ARGUMENT + mode.dslName
                    + "\"" + line.substring(end);
        }
        lines[target] = line;
        return String.join(LINE_BREAK, lines);
    }

    /**
     * One statement line with an argument cut out, with the comma and spaces before it.
     *
     * @param line    the statement line
     * @param opening where the argument's name starts
     * @param closing just past the argument's value
     * @return the line without it
     */
    private static String withoutArgument(String line, int opening, int closing) {
        int cut = opening;
        while (cut > 0 && line.charAt(cut - 1) == ' ') {
            cut--;
        }
        cut -= cut > 0 && line.charAt(cut - 1) == ',' ? 1 : 0;
        return line.substring(0, cut) + line.substring(closing);
    }

    /**
     * The DSL source with its labels written as one block at the end: every {@code label_region}
     * statement removed, its readers rewired past it, then one statement per label under
     * {@link #LABEL_STATEMENT_PREFIX} and its name, chained onto the graph's last statement.
     *
     * @param dslSource working graph
     * @param labels    the labels to write, in order; empty removes every label statement
     * @throws IllegalArgumentException when another statement already binds a label's id, or the
     *                                  graph has no statement for the labels to chain onto
     * @return the source with the label block
     */
    public static String withLabels(String dslSource, MeshLabels labels) {
        String source = dslSource;
        Set<String> bound = new HashSet<>();
        for (PythonParser.ParsedNode statement : PythonParser.parse(dslSource)) {
            if (LabelRegionNode.NODE_ID.equals(statement.type)) {
                source = remove(source, statement.id);
            } else {
                bound.add(statement.id);
            }
        }
        for (int label = 0; label < labels.names.size(); label++) {
            String name = labels.names.get(label);
            String id = LABEL_STATEMENT_PREFIX + name;
            if (bound.contains(id)) {
                throw new IllegalArgumentException("the working graph already binds " + id
                        + ", the id label " + name + " is saved under; rename one of them");
            }
            PackedPoints points = labels.pointsByLabel.get(label);
            source = appended(source, id + " = " + LabelRegionNode.NODE_ID + "("
                    + LabelRegionNode.GEOMETRY.name + "=" + lastGeometry(upstreamStatements(source))
                    + ", " + LabelRegionNode.LABEL.name + "=\"" + name
                    + "\", " + POINTS_ARGUMENT + SurfaceWaypoints.format(points, points.size()) + "\")");
        }
        return source;
    }

    /**
     * The {@code node.port} a statement reads its geometry from.
     *
     * @param statement parsed statement, or {@code null}
     * @return the reference, or {@code null} when the statement has no node-valued geometry input
     */
    public static String geometryInput(PythonParser.ParsedNode statement) {
        return statement != null
                && statement.arguments.get(DEFAULT_UPSTREAM_PORT)
                        instanceof PythonParser.NodeReference reference
                ? reference.nodeId + "." + reference.portName
                : null;
    }

    /**
     * The statement that writes a ring mark label: the one whose {@code label} argument names it.
     *
     * @param statements a graph's parsed statements
     * @param label      ring mark label
     * @return the last statement labelling it, or {@code null} when none does
     */
    public static PythonParser.ParsedNode labelledStatement(
            List<PythonParser.ParsedNode> statements, String label) {
        PythonParser.ParsedNode labelled = null;
        for (PythonParser.ParsedNode statement : statements) {
            if (label.equals(statement.arguments.get(LABEL_ARGUMENT))) {
                labelled = statement;
            }
        }
        return labelled;
    }

    /**
     * Replace a file's contents in one step, so a failure mid-write leaves the previous graph on
     * disk instead of a truncated one.
     *
     * @param path   file to replace
     * @param source full text the file should hold
     * @throws IOException when the neighbouring temporary file cannot be written or moved
     */
    public static void writeAtomically(Path path, String source) throws IOException {
        Platforms.files().local().writeAtomically(path, source.getBytes(StandardCharsets.UTF_8), false);
    }

    /**
     * One spline ring statement, written with fixed-precision anchors so a ring is always one
     * string and its reload re-traces the same curve.
     *
     * @param id            statement id to bind the ring to
     * @param geometryInput reference the ring reads its geometry from, as {@code node.port}
     * @param anchors       spline anchors
     * @param anchorCount   anchors to write from the front of the list
     * @return the statement text, without a trailing newline
     */
    public static String splineStatement(String id, String geometryInput, List<Vector3f> anchors,
            int anchorCount) {
        return splineStatement(id, geometryInput, anchors, anchorCount, null);
    }

    /**
     * One spline ring statement through authored anchors, with the base normal its plane leans
     * toward when one is given, written with fixed-precision coordinates.
     *
     * @param id            statement id to bind the ring to
     * @param geometryInput reference the ring reads its geometry from, as {@code node.port}
     * @param anchors       authored anchors
     * @param anchorCount   anchors to write from the front of the list
     * @param baseNormal    the base normal, or {@code null} to write none
     * @return the statement text, without a trailing newline
     */
    public static String splineStatement(String id, String geometryInput, List<Vector3f> anchors,
            int anchorCount, Vector3f baseNormal) {
        return id + " = spline_ring(geometry=" + geometryInput
                + ", " + POINTS_ARGUMENT + SurfaceWaypoints.format(anchors, anchorCount)
                + (baseNormal == null ? ""
                        : "\", " + NORMAL_ARGUMENT + SurfaceWaypoints.format(baseNormal))
                + "\", label=\"" + id + "\")";
    }

    /**
     * Where a statement appended to a graph reads its geometry: the last statement's surface.
     *
     * @param statements the graph's parsed statements, never empty
     * @return the reference, as {@code node.port}
     */
    private static String lastGeometry(List<PythonParser.ParsedNode> statements) {
        PythonParser.ParsedNode upstream = statements.get(statements.size() - 1);
        return upstream.id + "." + geometryPort(upstream.type);
    }

    /**
     * One ring statement, written with fixed-precision waypoints so a ring is always one string.
     *
     * @param id            statement id to bind the ring to
     * @param geometryInput reference the ring reads its geometry from, as {@code node.port}
     * @param waypoints     ring waypoints
     * @param waypointCount waypoints to write from the front of the list
     * @param tighten       whether the written statement tightens the ring with FlipOut
     * @param pin           whether the written statement holds the ring on its waypoints
     * @return the statement text, without a trailing newline
     */
    public static String statement(String id, String geometryInput, List<Vector3f> waypoints,
            int waypointCount, boolean tighten, boolean pin) {
        return id + " = loop_through_points(geometry=" + geometryInput
                + ", " + POINTS_ARGUMENT + SurfaceWaypoints.format(waypoints, waypointCount)
                + "\", tighten=" + tighten
                + ", pin=" + pin
                + ", label=\"" + id + "\")";
    }

    /**
     * The output port a downstream node should read a node type's surface from.
     *
     * @param nodeType DSL id of the upstream node
     * @return its first geometry-bundle output, or {@code geometry} when the type is unknown
     */
    public static String geometryPort(String nodeType) {
        Supplier<? extends MeshNode> supplier = NodeGraphRuntime.supplierFor(nodeType);
        if (supplier == null) {
            return DEFAULT_UPSTREAM_PORT;
        }
        for (OutputPort output : supplier.get().outputs()) {
            if (output.type == PortType.GEOMETRY_BUNDLE) {
                return output.name;
            }
        }
        return DEFAULT_UPSTREAM_PORT;
    }

    /**
     * The graph's statements, refusing a source with nothing for a ring to chain onto.
     *
     * @param dslSource working graph to parse
     * @throws IllegalArgumentException when the source holds no statement
     * @return the parsed statements, never empty
     */
    private static List<PythonParser.ParsedNode> upstreamStatements(String dslSource) {
        List<PythonParser.ParsedNode> statements = PythonParser.parse(dslSource);
        if (statements.isEmpty()) {
            throw new IllegalArgumentException(NO_UPSTREAM);
        }
        return statements;
    }

    /**
     * The id the next ring takes: one past the highest ring number anywhere in the file, refused
     * outright when the graph already binds it or binds any id twice.
     *
     * @param statements the graph's parsed statements
     * @param dslSource  the graph's text, scanned for ids and labels the parse does not expose
     * @param liveLabels ring labels the running graph holds that the text may not name
     * @throws IllegalArgumentException when an id repeats, or the minted id is already bound
     * @return the minted {@code ring_NN} id
     */
    private static String mintRingId(List<PythonParser.ParsedNode> statements, String dslSource,
            Collection<String> liveLabels) {
        Set<String> bound = new HashSet<>();
        for (PythonParser.ParsedNode statement : statements) {
            if (!bound.add(statement.id)) {
                throw new IllegalArgumentException("the working graph binds " + statement.id
                        + " twice; the graph keeps only the last of them, so nothing was written");
            }
        }
        int highest = Math.max(highestRingNumber(dslSource),
                highestRingNumber(String.join(LINE_BREAK, liveLabels)));
        String id = String.format(Locale.ROOT, "%s%02d", STATEMENT_ID_PREFIX, highest + 1);
        if (bound.contains(id)) {
            throw new IllegalArgumentException("the working graph already binds " + id
                    + ", the id the next ring would take, so nothing was written");
        }
        return id;
    }

    /**
     * The highest ring number the text carries, over {@code ring_NN} and legacy {@code ringN} ids,
     * labels and comments alike, or {@code -1} when it carries none. A word such as
     * {@code rings} is not a ring number and does not count.
     *
     * @param dslSource text to scan
     * @return the highest number found, or {@code -1}
     */
    private static int highestRingNumber(String dslSource) {
        int highest = -1;
        String bare = STATEMENT_ID_PREFIX.substring(0, STATEMENT_ID_PREFIX.length() - 1);
        for (int at = dslSource.indexOf(bare); at >= 0; at = dslSource.indexOf(bare, at + 1)) {
            if (at > 0 && isIdentifierPart(dslSource.charAt(at - 1))) {
                continue;
            }
            int digit = at + bare.length();
            if (digit < dslSource.length() && dslSource.charAt(digit) == '_') {
                digit++;
            }
            int end = digit;
            while (end < dslSource.length() && isDigit(dslSource.charAt(end))) {
                end++;
            }
            if (end == digit || end - digit > RING_NUMBER_DIGIT_CEILING) {
                continue;
            }
            if (end < dslSource.length() && isIdentifierPart(dslSource.charAt(end))) {
                continue;
            }
            highest = Math.max(highest, Integer.parseInt(dslSource.substring(digit, end)));
        }
        return highest;
    }

    /**
     * The one line binding a statement id.
     *
     * @param lines the graph's lines
     * @param id    statement id
     * @throws IllegalArgumentException when no line, or more than one line, binds the id
     * @return the line's index
     */
    private static int bindingLine(String[] lines, String id) {
        int target = -1;
        for (int line = 0; line < lines.length; line++) {
            if (!binds(lines[line], id)) {
                continue;
            }
            if (target >= 0) {
                throw new IllegalArgumentException("the working graph binds " + id
                        + " on more than one line, so the ring has no one statement to rewrite");
            }
            target = line;
        }
        if (target < 0) {
            throw new IllegalArgumentException("the working graph holds no statement "
                    + id + " to rewrite");
        }
        return target;
    }

    /**
     * One line with every whole-token occurrence of a reference swapped for another.
     *
     * @param text          line to rewrite
     * @param reference     {@code node.port} to replace, or {@code null} to leave the line alone
     * @param replacementTo {@code node.port} to put in its place, or {@code null} to leave it
     * @return the rewritten line
     */
    private static String rewired(String text, String reference, String replacementTo) {
        if (reference == null || replacementTo == null) {
            return text;
        }
        String out = text;
        for (int at = tokenIndex(out, reference, 0); at >= 0;
                at = tokenIndex(out, reference, at + replacementTo.length())) {
            out = out.substring(0, at) + replacementTo + out.substring(at + reference.length());
        }
        return out;
    }

    /**
     * Where a reference such as {@code ring_05.geometry} appears as a whole token, not as the
     * tail of a longer identifier.
     *
     * @param text  line to search
     * @param token reference to find
     * @param from  index to search from
     * @return the token's index, or -1 when it does not appear
     */
    private static int tokenIndex(String text, String token, int from) {
        boolean closedByIdentifier = isIdentifierPart(token.charAt(token.length() - 1));
        for (int at = text.indexOf(token, from); at >= 0; at = text.indexOf(token, at + 1)) {
            int end = at + token.length();
            boolean openEdge = at == 0 || !isIdentifierPart(text.charAt(at - 1));
            boolean closeEdge = !closedByIdentifier || end >= text.length()
                    || !isIdentifierPart(text.charAt(end));
            if (openEdge && closeEdge) {
                return at;
            }
        }
        return -1;
    }

    /**
     * Whether one line is the assignment binding a statement id.
     *
     * @param line line to test
     * @param id   statement id the line would bind
     * @return true when the line opens with {@code id =}
     */
    private static boolean binds(String line, String id) {
        if (!line.startsWith(id)) {
            return false;
        }
        int at = id.length();
        while (at < line.length() && line.charAt(at) == ' ') {
            at++;
        }
        return at < line.length() && line.charAt(at) == '=';
    }

    /**
     * The source with one statement on its own line at the end, whatever trailing blank lines the
     * source had.
     *
     * @param dslSource source to append to
     * @param body      statement text, without a newline
     * @return the appended source, ending in a newline
     */
    private static String appended(String dslSource, String body) {
        return dslSource.stripTrailing() + LINE_BREAK + body + LINE_BREAK;
    }

    private static boolean isIdentifierPart(char character) {
        return Character.isLetterOrDigit(character) || character == '_';
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    /**
     * Emit changed bisectors after their walls and reject cyclic wall references.
     * @param source DSL with the spline edits applied
     * @param savedId statement names indexed by ring, updated as bisectors are written
     * @param liveLabels names already used in the graph
     * @param tool ring ownership and mesh queries
     * @return updated graph text
     * @throws IllegalArgumentException when walls are missing or cyclic
     */
    public static String writeBisectors(String source, String[] savedId, Set<String> liveLabels, RingTool tool) {
        List<ConfirmedRing> confirmedRings = tool.confirmedRings;
        List<Integer> pending = new ArrayList<>();
        boolean bisectorsChanged = false;
        for (int ring = 0; ring < confirmedRings.size(); ring++) {
            int[] ends = confirmedRings.get(ring).bisectorEnds;
            if (ends == null || confirmedRings.get(ring).deleted) {
                continue;
            }
            pending.add(ring);
            bisectorsChanged |= confirmedRings.get(ring).unsaved;
            for (int end : ends) {
                int wall = tool.ringOfSerial(end);
                bisectorsChanged |= wall >= 0 && confirmedRings.get(wall).unsaved;
            }
        }
        for (int ring : bisectorsChanged ? pending : List.<Integer>of()) {
            if (savedId[ring] != null) {
                source = remove(source, savedId[ring]);
            }
        }
        while (bisectorsChanged && !pending.isEmpty()) {
            boolean wrote = false;
            for (Iterator<Integer> waiting = pending.iterator(); waiting.hasNext();) {
                int ring = waiting.next();
                ConfirmedRing written = confirmedRings.get(ring);
                int[] ends = written.bisectorEnds;
                String[] walls = new String[2];
                for (int end = 0; end < 2; end++) {
                    int wall = tool.ringOfSerial(ends[end]);
                    walls[end] = wall < 0 || pending.contains(wall) ? null
                            : savedId[wall] != null ? savedId[wall]
                                    : confirmedRings.get(wall).sourceLabel;
                }
                if (walls[0] == null || walls[1] == null) {
                    continue;
                }
                savedId[ring] = savedId[ring] != null ? savedId[ring]
                        : nextRingId(source, liveLabels);
                int[] authored = written.authoredVertexId;
                int[] stretch = written.bisectorStretch;
                source = withMode(appendBisector(source,
                        savedId[ring], SurfaceWaypoints.points(SurfaceWaypoints.resolvingPoints(
                                tool.geodesics.metric.nearestVertex, authored, authored.length)),
                        authored.length, walls, stretch == null ? null
                                : SurfaceWaypoints.resolvingPoints(
                                        tool.geodesics.metric.nearestVertex, stretch,
                                        stretch.length)),
                        savedId[ring], written.mode);
                waiting.remove();
                wrote = true;
            }
            if (!wrote) {
                throw new IllegalArgumentException(pending.size() + " bisector(s) end on "
                        + "each other in a cycle or on a wall that is gone, so none can be "
                        + "written after its walls");
            }
        }
        return source;
    }
}

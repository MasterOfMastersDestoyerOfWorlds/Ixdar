package benchmark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import ixdar.geometry.mesh.data.bundle.CurveGeometry;
import ixdar.geometry.mesh.data.bundle.GeometryBundle;
import ixdar.geometry.mesh.data.representation.MeshTopology;
import ixdar.geometry.mesh.data.representation.PackedPoints;
import ixdar.nodegraph.runtime.GraphNodeContext;
import ixdar.nodegraph.runtime.NodeGraphRuntime;

/**
 * Builds every bundled DSL that calls a curve node and writes each curve output's points and each
 * mesh output's vertex count and position hash to {@code target/curve-dsl-build.txt} and
 * {@code target/curve-dsl-positions.txt}; diff the files from two builds. Run it explicitly with
 * {@code mvn test -Dtest=BundledCurveDslBenchmark}.
 */
public final class BundledCurveDslBenchmark {

    private static final Path RESOURCES = Path.of("src/main/resources");

    private static final Path DSL_FOLDER = RESOURCES.resolve("dsl");

    private static final Path LIBRARY_FOLDER = DSL_FOLDER.resolve("lib");

    private static final String DSL_SUFFIX = ".dsl";

    private static final Path SUMMARY = Path.of("target/curve-dsl-build.txt");

    private static final Path POSITIONS = Path.of("target/curve-dsl-positions.txt");

    private static final long BUILD_SECONDS = 120;

    private static final int HASH_DIGITS = 16;

    private static final int BYTE_BITS = 8;

    private static final List<String> CURVE_NODES = List.of("curve_bezier", "circle_curve", "join_curves",
            "merge_curves", "resample_curve", "curve_to_mesh", "offset_curve", "transform_geometry", "curve_deform",
            "curve_boolean", "fill_curve", "curve_through_points", "function_curve", "float_curve", "mesh_to_curve",
            "bi_rail_loft", "svg_to_curves", "trace_outline");

    /**
     * Builds each curve DSL and writes the two files; a DSL that fails or overruns is recorded as
     * such and the run goes on.
     *
     * @throws IOException   when a DSL cannot be listed or a file written
     * @throws NoSuchAlgorithmException never, SHA-256 exists
     */
    @Test
    public void buildEveryCurveDsl() throws IOException, NoSuchAlgorithmException {
        List<Path> libraries;
        List<Path> programs;
        try (Stream<Path> files = Files.walk(DSL_FOLDER)) {
            List<Path> all = files.filter(file -> file.toString().endsWith(DSL_SUFFIX)).sorted().toList();
            libraries = all.stream().filter(file -> file.startsWith(LIBRARY_FOLDER)).toList();
            programs = all.stream().filter(file -> !file.startsWith(LIBRARY_FOLDER)).toList();
        }
        List<String> curveLibraries = new ArrayList<>();
        for (Path library : libraries) {
            if (CURVE_NODES.stream().anyMatch(Files.readString(library, StandardCharsets.UTF_8)::contains)) {
                curveLibraries.add("from lib." + library.getFileName().toString().replace(DSL_SUFFIX, "") + " import");
            }
        }
        List<String> summary = new ArrayList<>();
        List<String> positions = new ArrayList<>();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Path program : programs) {
            String text = Files.readString(program, StandardCharsets.UTF_8);
            if (CURVE_NODES.stream().noneMatch(text::contains) && curveLibraries.stream().noneMatch(text::contains)) {
                continue;
            }
            String name = RESOURCES.relativize(program).toString().replace('\\', '/');
            CompletableFuture<NodeGraphRuntime> build = CompletableFuture.supplyAsync(() -> {
                NodeGraphRuntime runtime = NodeGraphRuntime.fromSource(text, program);
                runtime.keepIntermediates = true;
                try {
                    runtime.executeGraphResult(runtime.lastId(), NodeGraphRuntime.RESULT, Map.of());
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
                return runtime;
            });
            NodeGraphRuntime runtime;
            try {
                runtime = build.get(BUILD_SECONDS, TimeUnit.SECONDS);
            } catch (ExecutionException failure) {
                summary.add(name + " FAILED " + failure.getCause());
                continue;
            } catch (TimeoutException | InterruptedException failure) {
                summary.add(name + " TIMED OUT");
                continue;
            }
            for (GraphNodeContext record : runtime.treeRecords()) {
                for (Map.Entry<String, Object> output : record.getOutputsSnapshot().entrySet()) {
                    if (!(output.getValue() instanceof GeometryBundle bundle)) {
                        continue;
                    }
                    String label = name + " " + record.path + "." + output.getKey();
                    CurveGeometry curves = CurveGeometry.of(bundle);
                    MeshTopology mesh = bundle.mesh();
                    List<String> kinds = new ArrayList<>();
                    List<PackedPoints> points = new ArrayList<>();
                    List<String> counts = new ArrayList<>();
                    if (curves != null) {
                        kinds.add("curve");
                        points.add(curves.positions);
                        counts.add("curves=" + curves.curveCount() + " points=" + curves.pointCount());
                        positions.add(label + " curve " + Arrays.toString(curves.positions.toArray()));
                    }
                    if (mesh != null && mesh.vertexCount() > 0) {
                        kinds.add("mesh");
                        points.add(mesh.packedPositions(null));
                        counts.add("vertices=" + mesh.vertexCount() + " faces=" + mesh.faceCount() + " boundaryEdges="
                                + mesh.boundaryEdgeCount());
                        positions.add(label + " mesh " + Arrays.toString(points.get(points.size() - 1).toArray()));
                    }
                    for (int kind = 0; kind < kinds.size(); kind++) {
                        for (float value : points.get(kind).toArray()) {
                            int bits = Float.floatToIntBits(value);
                            for (int shift = 0; shift < Integer.SIZE; shift += BYTE_BITS) {
                                digest.update((byte) (bits >> shift));
                            }
                        }
                        summary.add(label + " " + kinds.get(kind) + " " + counts.get(kind) + " sha="
                                + HexFormat.of().formatHex(digest.digest()).substring(0, HASH_DIGITS));
                    }
                }
            }
        }
        Files.write(SUMMARY, summary, StandardCharsets.UTF_8);
        Files.write(POSITIONS, positions, StandardCharsets.UTF_8);
    }
}

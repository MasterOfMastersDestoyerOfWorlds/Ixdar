package ixdar.geometry.mesh.quadlayout.motorcycle.model;

import java.util.ArrayList;
import java.util.List;

import ixdar.geometry.mesh.quadlayout.motorcycle.ChartWalker;

/**
 * One motorcycle trace: iso-line state, collision history, and segment chain.
 */
public final class Trace {

    public final int traceId;
    public final int originNodeId;
    public final int singularityVertexId;
    public final TraceAxis spawnAxis;
    public final int spawnSign;
    public final TracePort spawnPort;
    public final boolean featureTrace;

    public final List<MetOtherTraceEntry> metOtherTraces = new ArrayList<>();
    public final List<TraceSegment> segments = new ArrayList<>();
    public final List<Integer> arcNodeIds = new ArrayList<>();

    /**
     * Arc ids along this trace in travel order, filled by the post-build
     * subdivision pass; {@code chainArcIds.get(k)} spans parametric lengths
     * {@code [chainNodeLengths.get(k), chainNodeLengths.get(k + 1))}.
     */
    public final List<Integer> chainArcIds = new ArrayList<>();

    /**
     * Cumulative parametric length at each chain node, parallel to
     * {@link #arcNodeIds}; one entry longer than {@link #chainArcIds}.
     */
    public final List<Double> chainNodeLengths = new ArrayList<>();

    public ChartWalker.State state;
    public double parametricLengthSoFar;
    public boolean alive = true;
    public int currentNodeId;
    public double eppsteinStopLength = Double.NaN;
    public boolean sawFirstSectorCollision;

    /**
     * Whether the trace stops at {@code n_i*} like a classical motorcycle. Set on traces from
     * regular seeds, which have no separatrix whose direction the α bound could protect.
     *
     * <p>See also: LCK21a Section 3
     */
    public boolean stopsAtFirstSectorMeeting;

    /**
     * Ordinal of the current face visit, incremented every time the trace enters a
     * face (edge crossing or vertex fan transition; spawn is visit 0). Stamped onto
     * laid {@link TraceSegment}s so meetings can be identified combinatorially as
     * chord pairs.
     */
    public int faceVisitCount;

    /**
     * Serial of this trace's latest enqueued event. A trace has exactly one live
     * pending event; any state change enqueues a successor with a higher serial, so
     * the main loop drops an event whose serial no longer matches — exact
     * supersession, replacing the parametric-length staleness epsilon.
     */
    public int pendingEventSerial;

    /**
     * Whether this trace has already been carried across a face boundary its
     * level line had no forward exit from. A chart cell with a degenerate image
     * hands the trace straight back, so a second stall ends the trace rather
     * than bouncing it between the two faces forever.
     */
    public boolean stalledCrossingTaken;

    /**
     * Whether this trace ended by running onto another trace's trail along its own
     * line and stands nowhere that trail does not, so it contributes no arc of its
     * own and must not be finalized into a dangling one.
     */
    public boolean coveredByAnotherTrail;

    /**
     * Creates a live motorcycle trace from a spawn port.
     *
     * @param traceId             unique trace id
     * @param originNodeId        T-mesh node at trace origin
     * @param singularityVertexId singularity vertex id, or -1 for feature traces
     * @param port                spawn port
     * @param startU              initial u
     * @param startV              initial v
     * @param featureTrace        true for immortal boundary/feature traces
     */
    public Trace(int traceId, int originNodeId, int singularityVertexId, TracePort port,
            double startU, double startV, boolean featureTrace) {
        this.traceId = traceId;
        this.originNodeId = originNodeId;
        this.singularityVertexId = singularityVertexId;
        this.spawnAxis = port.axis;
        this.spawnSign = port.sign;
        this.spawnPort = port;
        this.featureTrace = featureTrace;
        this.state = new ChartWalker.State(port.activeFace, startU, startV, port.axis, port.sign);
        this.currentNodeId = originNodeId;
        this.arcNodeIds.add(originNodeId);
    }

    /**
     * Locate the arc containing parametric length {@code parametricLength} along
     * this trace, using the chain tables built by the subdivision pass.
     *
     * @param parametricLength distance from the trace origin in chart units
     * @return arc id of the containing arc, or -1 when the trace has no arcs
     */
    public int arcAtParametricLength(double parametricLength) {
        if (chainArcIds.isEmpty()) {
            return -1;
        }
        int low = 0;
        int high = chainArcIds.size() - 1;
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (chainNodeLengths.get(mid) <= parametricLength) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return chainArcIds.get(low);
    }

    /**
     * Distance ahead of one traversal to where it runs onto another travelling the
     * same iso-line, or {@link Double#POSITIVE_INFINITY} when it never does. A
     * motorcycle stops at the first point another reached no later, so two coming
     * head-on stop where their travelled lengths agree.
     *
     * <p>See also: EGK*08 Section 2
     *
     * @param ourStart    our position along the shared line
     * @param ourLength   our travelled length at {@code ourStart}
     * @param ourSign     our direction along the line
     * @param theirStart  the other traversal's position on the line
     * @param theirLength its travelled length at {@code theirStart}
     * @param theirSign   its direction along the line
     * @return distance from {@code ourStart} in our direction to the crash
     */
    public static double collinearCrashDistance(double ourStart, double ourLength, int ourSign,
            double theirStart, double theirLength, int theirSign) {
        double gap = (theirStart - ourStart) * ourSign;
        if (gap <= 0.0) {
            return Double.POSITIVE_INFINITY;
        }
        if (theirSign == ourSign) {
            return ourLength + gap >= theirLength ? gap : Double.POSITIVE_INFINITY;
        }
        double distance = (theirLength + gap - ourLength) * 0.5;
        if (distance > gap) {
            return Double.POSITIVE_INFINITY;
        }
        return Math.max(0.0, distance);
    }

    /**
     * Signed αij at the start of trace ti: the ccw angle from ti's forward
     * direction to {@code lij · ti.forward − lji · tj.forward}, positive when j
     * lies on ti's ccw side.
     *
     * <p>See also: LCK21a Section 3
     *
     * @param tiAxis parametric axis of trace ti at the intersection face
     * @param tiSign sign of ti along {@code tiAxis}
     * @param tjAxis parametric axis of trace tj at the same intersection face (in
     *               ti's local chart)
     * @param tjSign sign of tj along {@code tjAxis}
     * @param lij    parametric length along ti from i to the intersection
     * @param lji    parametric length along tj from j to the intersection
     * @return signed αij in radians in (−π, π]
     */
    public static double computeAlphaIj(TraceAxis tiAxis, int tiSign,
            TraceAxis tjAxis, int tjSign, double lij, double lji) {
        double[] tiForward = tiAxis.direction(tiSign);
        double[] tjForward = tjAxis.direction(tjSign);
        double cross = tiForward[0] * tjForward[1] - tiForward[1] * tjForward[0];
        double dot = tiForward[0] * tjForward[0] + tiForward[1] * tjForward[1];
        return Math.atan2(-lji * cross, lij - lji * dot);
    }

    /**
     * Whether a meeting is one of the sector meetings LCK21a §3 defines {@code n_i*} by: another
     * trace, reaching the intersection closer to its own origin, starting inside this trace's
     * π/2-sector. The tracing stop and the validity constraint both select {@code n_i*}.
     *
     * @param meeting meeting recorded on this trace
     * @return true when the meeting qualifies
     */
    public boolean isSectorMeeting(MetOtherTraceEntry meeting) {
        return meeting.otherTraceId != traceId
                && meeting.theirParametricLength < meeting.ourParametricLength
                && Math.abs(meeting.signedAngle) < Math.PI / 4.0;
    }

    /**
     * Records a meeting and applies the stopping test at it. A crossing of the trace's own trail
     * counts like any other: LCK21a §3 stops on every intersected trace, so deferring it would
     * stop the trace later, past its last node.
     *
     * @param other        other trace, or this one at a self-crossing
     * @param ourLength    parametric length along this trace to the intersection
     * @param theirLength  parametric length along the other trace to the
     *                     intersection
     * @param alphaIj      signed αij from {@code computeAlphaIj} at this meeting
     * @param alphaBound   maximum deviation in radians
     * @param ourAxis      this trace's travel axis in the meeting face's chart
     * @param ourSign      this trace's travel sign along {@code ourAxis}
     * @param otherAxis    the other trace's travel axis in the same chart
     * @param otherSign    the other trace's travel sign along {@code otherAxis}
     * @param ourVisitId   this trace's face-visit ordinal at the meeting
     * @param otherVisitId the other trace's face-visit ordinal at the meeting
     */
    public void recordMeeting(Trace other, double ourLength, double theirLength,
            double alphaIj, double alphaBound,
            TraceAxis ourAxis, int ourSign, TraceAxis otherAxis, int otherSign,
            int ourVisitId, int otherVisitId) {
        MetOtherTraceEntry meeting = new MetOtherTraceEntry(other.traceId, alphaIj, ourLength,
                theirLength, ourAxis, ourSign, otherAxis, otherSign, ourVisitId, otherVisitId);
        metOtherTraces.add(meeting);
        if (!sawFirstSectorCollision && isSectorMeeting(meeting)) {
            sawFirstSectorCollision = true;
            if (Double.isNaN(eppsteinStopLength)) {
                eppsteinStopLength = ourLength;
            }
        }
        if (featureTrace) {
            return;
        }
        boolean positive = false;
        boolean negative = false;
        for (MetOtherTraceEntry entry : metOtherTraces) {
            if (entry.ourAxis == entry.otherAxis) {
                continue;
            }
            if (entry.signedAngle >= 0.0 && entry.signedAngle <= alphaBound) {
                positive = true;
            }
            if (entry.signedAngle <= 0.0 && entry.signedAngle >= -alphaBound) {
                negative = true;
            }
        }
        if (positive && negative || stopsAtFirstSectorMeeting && sawFirstSectorCollision) {
            alive = false;
        }
    }
}

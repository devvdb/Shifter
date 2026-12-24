package org.spud114.shifter;

/** Pure geometry for the experimental three-keyframe camera; no server dependencies. */
final class CameraPath {
    record Pose(double x, double y, double z, float yaw, float pitch) {}

    private CameraPath() {}

    static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    static double angle(double from, double to, double t) {
        double delta = ((to - from + 540) % 360) - 180;
        return from + delta * t;
    }

    static double spline(double p0, double p1, double p2, double p3, double t) {
        // Catmull-Rom; clamp overshoot for camera safety in this prototype.
        double v = 0.5 * ((2 * p1) + (-p0 + p2) * t
                + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t
                + (-p0 + 3 * p1 - 3 * p2 + p3) * t * t * t);
        return Math.max(Math.min(p1, p2), Math.min(Math.max(p1, p2), v));
    }

    static Pose sample(Pose a, Pose b, Pose c, double progress) {
        double p = ease(progress);
        boolean first = p <= 0.5;
        double t = first ? p * 2 : (p - 0.5) * 2;
        Pose p0 = first ? a : a;
        Pose p1 = first ? a : b;
        Pose p2 = first ? b : c;
        Pose p3 = first ? c : c;
        double yawStart = first ? a.yaw : b.yaw;
        double yawEnd = first ? b.yaw : c.yaw;
        return new Pose(spline(p0.x,p1.x,p2.x,p3.x,t),
                spline(p0.y,p1.y,p2.y,p3.y,t),
                spline(p0.z,p1.z,p2.z,p3.z,t),
                (float) angle(yawStart,yawEnd,t),
                (float) (p1.pitch + (p2.pitch - p1.pitch) * t));
    }

    static float[] lookAt(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx-x, dy=ty-y, dz=tz-z;
        double horizontal = Math.hypot(dx,dz);
        if (horizontal < 0.0001 && Math.abs(dy)<0.0001) return new float[] {0,0};
        return new float[] {(float)Math.toDegrees(Math.atan2(-dx,dz)),
                (float)-Math.toDegrees(Math.atan2(dy,horizontal))};
    }
}

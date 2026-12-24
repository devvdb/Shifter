package org.spud114.shifter;

import java.util.List;

/** Absolute-time path; a cut holds the previous pose until the cut tick. */
final class DirectorTimeline {
    record Key(int tick, CameraPath.Pose pose, boolean cut) {}
    static final int MAX_TICKS = 72000;
    static int ticks(String seconds) {
        double n = Double.parseDouble(seconds);
        if (!Double.isFinite(n) || n < 0 || n > MAX_TICKS / 20.0)
            throw new IllegalArgumentException("Time must be 0..3600 seconds");
        return (int)Math.round(n * 20);
    }
    static CameraPath.Pose sample(List<Key> keys, int tick) {
        if (keys.isEmpty()) throw new IllegalArgumentException("No points");
        if (tick <= keys.getFirst().tick()) return keys.getFirst().pose();
        for (int i=1; i<keys.size(); i++) {
            Key b=keys.get(i), a=keys.get(i-1);
            if (tick > b.tick()) continue;
            if (tick == b.tick()) return b.pose();
            if (b.cut()) return a.pose();
            double t=(tick-a.tick())/(double)(b.tick()-a.tick());
            CameraPath.Pose p=a.pose(), q=b.pose();
            CameraPath.Pose prev=i<2 || a.cut()?p:keys.get(i-2).pose();
            CameraPath.Pose next=i+1>=keys.size() || keys.get(i+1).cut()?q:keys.get(i+1).pose();
            return new CameraPath.Pose(CameraPath.spline(prev.x(),p.x(),q.x(),next.x(),t),
                CameraPath.spline(prev.y(),p.y(),q.y(),next.y(),t),
                CameraPath.spline(prev.z(),p.z(),q.z(),next.z(),t),
                (float)CameraPath.angle(p.yaw(),q.yaw(),t),
                (float)(p.pitch()+(q.pitch()-p.pitch())*t));
        }
        return keys.getLast().pose();
    }
}

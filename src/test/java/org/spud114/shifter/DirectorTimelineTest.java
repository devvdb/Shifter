package org.spud114.shifter;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class DirectorTimelineTest {
    private static DirectorTimeline.Key key(int t,double x,float yaw,boolean cut) {
        return new DirectorTimeline.Key(t,new CameraPath.Pose(x,10,0,yaw,0),cut);
    }
    @Test public void individualTimesAndEndpoints(){
        var keys=List.of(key(0,0,0,false),key(20,10,20,false),key(100,30,40,false));
        assertEquals(0,DirectorTimeline.sample(keys,0).x(),1e-9);
        assertEquals(10,DirectorTimeline.sample(keys,20).x(),1e-9);
        assertEquals(30,DirectorTimeline.sample(keys,100).x(),1e-9);
        assertEquals(30,DirectorTimeline.sample(keys,120).x(),1e-9);
    }
    @Test public void cutDoesNotTravelThroughTerrain(){
        var keys=List.of(key(0,0,0,false),key(40,1000,90,true),key(80,1010,120,false));
        assertEquals(0,DirectorTimeline.sample(keys,39).x(),1e-9);
        assertEquals(1000,DirectorTimeline.sample(keys,40).x(),1e-9);
        assertTrue(DirectorTimeline.sample(keys,60).x()>1000);
    }
    @Test public void yawUsesShortestArc(){
        var keys=List.of(key(0,0,179,false),key(20,10,-179,false));
        assertEquals(180,DirectorTimeline.sample(keys,10).yaw(),1e-6);
    }
    @Test public void decimalSecondsRoundToTicks(){
        assertEquals(25,DirectorTimeline.ticks("1.25"));
        assertEquals(0,DirectorTimeline.ticks("0"));
    }
    @Test(expected=IllegalArgumentException.class) public void negativeRejected(){DirectorTimeline.ticks("-1");}
    @Test(expected=IllegalArgumentException.class) public void nanRejected(){DirectorTimeline.ticks("NaN");}
}

package org.spud114.shifter;

import org.junit.Test;
import static org.junit.Assert.*;

public class CameraPathTest {
    @Test public void endpointsAndMiddleKeyframe() {
        var a=new CameraPath.Pose(0,2,0,0,0);
        var b=new CameraPath.Pose(5,4,8,45,10);
        var c=new CameraPath.Pose(10,8,20,90,20);
        assertEquals(0, CameraPath.sample(a,b,c,0).x(),1e-9);
        assertEquals(5, CameraPath.sample(a,b,c,.5).x(),1e-9);
        assertEquals(10, CameraPath.sample(a,b,c,1).x(),1e-9);
        assertEquals(8, CameraPath.sample(a,b,c,1).y(),1e-9);
    }
    @Test public void easingAndYawWrap() {
        assertEquals(0,CameraPath.ease(-4),1e-9);
        assertEquals(1,CameraPath.ease(7),1e-9);
        assertEquals(.5,CameraPath.ease(.5),1e-9);
        assertEquals(360,CameraPath.angle(350,10,.5),1e-9);
    }
    @Test public void lookAtForward() {
        float[] look=CameraPath.lookAt(0,0,0,0,0,5);
        assertEquals(0,look[0],.01);
        assertEquals(0,look[1],.01);
        assertEquals(-90,CameraPath.lookAt(0,0,0,0,5,0)[1],.01);
    }
}

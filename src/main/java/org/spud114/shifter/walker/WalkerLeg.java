package org.spud114.shifter.walker;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;

public class WalkerLeg {

    /*
     * Normal horizontal distance before a planted
     * foot decides it needs another step.
     */
    private static final double STEP_TRIGGER_DISTANCE =
            10.0;

    /*
     * Absolute safety distance.
     *
     * If camera turning / terrain / body movement causes
     * a foot to get much too far from its natural position,
     * force a step.
     */

    private static final double STEP_LEAD_DISTANCE =
            7.0;

    private static final double STEP_HEIGHT =
            5.0;

    private static final int LIFT_TICKS =
            4;

    private static final int SWING_TICKS =
            7;

    private static final int LOWER_TICKS =
            4;

    /*
     * Same common rotation pivot used by WalkerModel.
     *
     * All three leg anchors rotate around this point.
     */
    private static final double MODEL_PIVOT_X =
            -43.0625;

    private static final double MODEL_PIVOT_Z =
            8.625;

    private final World world;

    private final double modelScale;

    /*
     * Original foot position from your model.
     */
    private final Vector localFootAnchor;

    private WalkerLegState state =
            WalkerLegState.PLANTED;

    private Location plantedFoot;

    private Location stepStart;

    private Location stepTarget;

    private Location currentFoot;

    private int stateTick =
            0;

    /*
     * Combat uses this to recognize a new landing.
     */
    private long landingSerial =
            0;

    public WalkerLeg(
            World world,
            Vector localFootAnchor
    ) {

        this(
                world,
                localFootAnchor,
                1.0
        );
    }

    public WalkerLeg(
            World world,
            Vector localFootAnchor,
            double modelScale
    ) {

        this.world =
                world;

        this.localFootAnchor =
                localFootAnchor.clone();

        this.modelScale =
                Math.max(
                        0.10,
                        modelScale
                );
    }

    /*
     * ========================================
     * INITIALIZE
     * ========================================
     */

    public void initialize(
            Location walkerRoot,
            double modelYawDegrees
    ) {

        Location naturalFoot =
                getNaturalFootPosition(
                        walkerRoot,
                        modelYawDegrees
                );

        naturalFoot.setY(
                getGroundY(
                        naturalFoot.getX(),
                        naturalFoot.getZ()
                )
        );

        plantedFoot =
                naturalFoot.clone();

        currentFoot =
                naturalFoot.clone();

        stepStart =
                null;

        stepTarget =
                null;

        state =
                WalkerLegState.PLANTED;

        stateTick =
                0;

        landingSerial =
                0;
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick(
            Location walkerRoot,
            Vector walkerMovement,
            boolean allowNewStep,
            double modelYawDegrees
    ) {

        /*
         * ========================================
         * PLANTED
         * ========================================
         */

        if (state ==
                WalkerLegState.PLANTED) {

            /*
             * Absolutely do NOT slide a planted foot.
             */
            currentFoot =
                    plantedFoot.clone();

            if (!allowNewStep) {
                return;
            }

            Location naturalFoot =
                    getNaturalFootPosition(
                            walkerRoot,
                            modelYawDegrees
                    );

            /*
             * Normal horizontal lag.
             */
            double horizontalLag =
                    horizontalDistance(
                            plantedFoot,
                            naturalFoot
                    );

            /*
             * IMPORTANT:
             *
             * Do NOT use vertical distance here.
             *
             * The articulated Netherite pieces are specifically
             * designed to extend vertically between the planted
             * foot and the rising body.
             *
             * Using 3-D distance makes a low foot repeatedly try
             * to reposition whenever the body climbs upward.
             */
            if (horizontalLag
                    >= STEP_TRIGGER_DISTANCE * modelScale) {

                beginStep(
                        walkerRoot,
                        walkerMovement,
                        modelYawDegrees
                );
            }

            return;
        }

        /*
         * ========================================
         * LIFTING
         * ========================================
         */

        if (state ==
                WalkerLegState.LIFTING) {

            stateTick++;

            double t =
                    smoothStep(
                            stateTick
                                    /
                                    (double)
                                            LIFT_TICKS
                    );

            currentFoot =
                    stepStart.clone();

            currentFoot.setY(
                    lerp(
                            stepStart.getY(),
                            getRaisedY(),
                            t
                    )
            );

            if (stateTick
                    >= LIFT_TICKS) {

                state =
                        WalkerLegState.SWINGING;

                stateTick =
                        0;
            }

            return;
        }

        /*
         * ========================================
         * SWINGING
         * ========================================
         */

        if (state ==
                WalkerLegState.SWINGING) {

            stateTick++;

            double t =
                    smoothStep(
                            stateTick
                                    /
                                    (double)
                                            SWING_TICKS
                    );

            double x =
                    lerp(
                            stepStart.getX(),
                            stepTarget.getX(),
                            t
                    );

            double z =
                    lerp(
                            stepStart.getZ(),
                            stepTarget.getZ(),
                            t
                    );

            currentFoot =
                    new Location(
                            world,
                            x,
                            getRaisedY(),
                            z
                    );

            if (stateTick
                    >= SWING_TICKS) {

                state =
                        WalkerLegState.LOWERING;

                stateTick =
                        0;
            }

            return;
        }

        /*
         * ========================================
         * LOWERING
         * ========================================
         */

        if (state ==
                WalkerLegState.LOWERING) {

            stateTick++;

            double t =
                    smoothStep(
                            stateTick
                                    /
                                    (double)
                                            LOWER_TICKS
                    );

            currentFoot =
                    stepTarget.clone();

            currentFoot.setY(
                    lerp(
                            getRaisedY(),
                            stepTarget.getY(),
                            t
                    )
            );

            if (stateTick
                    >= LOWER_TICKS) {

                plantedFoot =
                        stepTarget.clone();

                currentFoot =
                        plantedFoot.clone();

                state =
                        WalkerLegState.PLANTED;

                stateTick =
                        0;

                /*
                 * Combat foot-impact notification.
                 */
                landingSerial++;
            }
        }
    }

    /*
     * ========================================
     * BEGIN STEP
     * ========================================
     */

    private void beginStep(
            Location walkerRoot,
            Vector walkerMovement,
            double modelYawDegrees
    ) {

        stepStart =
                plantedFoot.clone();

        /*
         * New target follows the rotated leg layout.
         */
        Location target =
                getNaturalFootPosition(
                        walkerRoot,
                        modelYawDegrees
                );

        /*
         * Give moving legs a little forward lead.
         */
        Vector lead =
                walkerMovement.clone();

        lead.setY(
                0
        );

        if (lead.lengthSquared()
                >
                0.0001) {

            lead.normalize()
                    .multiply(
                            STEP_LEAD_DISTANCE * modelScale
                    );

            target.add(
                    lead
            );
        }

        /*
         * Terrain is sampled only for the new landing
         * position.
         */
        target.setY(
                getGroundY(
                        target.getX(),
                        target.getZ()
                )
        );

        stepTarget =
                target;

        state =
                WalkerLegState.LIFTING;

        stateTick =
                0;
    }

    /*
     * ========================================
     * MODEL OFFSET
     * ========================================
     *
     * This is still ONE logical foot offset.
     *
     * WalkerModel is now responsible for distributing
     * this offset differently through the five pieces.
     */

    public Vector getModelOffset(
            Location walkerRoot,
            double modelYawDegrees
    ) {

        if (currentFoot ==
                null) {

            return new Vector(
                    0,
                    0,
                    0
            );
        }

        Location naturalFoot =
                getNaturalFootPosition(
                        walkerRoot,
                        modelYawDegrees
                );

        return currentFoot
                .toVector()
                .subtract(
                        naturalFoot.toVector()
                );
    }

    /*
     * ========================================
     * ROTATED NATURAL FOOT POSITION
     * ========================================
     */

    private Location getNaturalFootPosition(
            Location walkerRoot,
            double modelYawDegrees
    ) {

        double pivotX =
                MODEL_PIVOT_X
                        *
                        modelScale;

        double pivotZ =
                MODEL_PIVOT_Z
                        *
                        modelScale;

        double scaledAnchorX =
                localFootAnchor.getX()
                        *
                        modelScale;

        double scaledAnchorZ =
                localFootAnchor.getZ()
                        *
                        modelScale;

        double relativeX =
                scaledAnchorX
                        -
                        pivotX;

        double relativeZ =
                scaledAnchorZ
                        -
                        pivotZ;

        double radians =
                Math.toRadians(
                        modelYawDegrees
                );

        double cos =
                Math.cos(
                        radians
                );

        double sin =
                Math.sin(
                        radians
                );

        double rotatedX =
                relativeX * cos
                        +
                        relativeZ * sin;

        double rotatedZ =
                -relativeX * sin
                        +
                        relativeZ * cos;

        double finalX =
                pivotX
                        +
                        rotatedX;

        double finalZ =
                pivotZ
                        +
                        rotatedZ;

        return walkerRoot
                .clone()
                .add(
                        finalX,
                        localFootAnchor.getY()
                                *
                                modelScale,
                        finalZ
                );
    }

    /*
     * ========================================
     * HELPERS
     * ========================================
     */

    private double getRaisedY() {

        return Math.max(
                stepStart.getY(),
                stepTarget.getY()
        )
                +
                STEP_HEIGHT
                        *
                        modelScale;
    }

    private double getGroundY(
            double x,
            double z
    ) {

        return world
                .getHighestBlockAt(
                        (int)
                                Math.floor(
                                        x
                                ),
                        (int)
                                Math.floor(
                                        z
                                )
                )
                .getY()
                +
                1.0;
    }

    private double horizontalDistance(
            Location first,
            Location second
    ) {

        double dx =
                first.getX()
                        -
                        second.getX();

        double dz =
                first.getZ()
                        -
                        second.getZ();

        return Math.sqrt(
                dx * dx
                        +
                        dz * dz
        );
    }

    private double lerp(
            double start,
            double end,
            double t
    ) {

        return start
                +
                (
                        end
                                -
                                start
                )
                        *
                        t;
    }

    private double smoothStep(
            double value
    ) {

        double t =
                Math.max(
                        0.0,
                        Math.min(
                                1.0,
                                value
                        )
                );

        return t
                *
                t
                *
                (
                        3.0
                                -
                                2.0
                                        *
                                        t
                );
    }

    /*
     * ========================================
     * ACCESS
     * ========================================
     */

    public WalkerLegState getState() {

        return state;
    }

    public boolean isStepping() {

        return state
                !=
                WalkerLegState.PLANTED;
    }

    public Location getCurrentFoot() {

        return currentFoot ==
                null
                ?
                null
                :
                currentFoot.clone();
    }

    public long getLandingSerial() {

        return landingSerial;
    }
}
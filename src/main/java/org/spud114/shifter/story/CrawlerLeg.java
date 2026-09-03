package org.spud114.shifter.story;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One logical Crawler leg.
 *
 * This intentionally uses the SAME locomotion model as the
 * Shifter WalkerLeg:
 *
 * PLANTED -> LIFTING -> SWINGING -> LOWERING -> PLANTED
 *
 * A planted foot stays fixed in world space. The body moves
 * away from it until the leg exceeds its trigger distance,
 * then that foot is physically picked up and placed again.
 *
 * CrawlerManager distributes this one logical foot offset
 * through the visible leg chain:
 *
 * foot = 100%
 * middle pieces = progressively less
 * hip = 0%
 *
 * That is the same articulation principle used by WalkerModel.
 */
public final class CrawlerLeg {

    private enum State {
        PLANTED,
        LIFTING,
        SWINGING,
        LOWERING
    }

    /*
     * These are the small-Crawler equivalents of WalkerLeg's
     * trigger / lead / height distances.
     *
     * They scale with the model, so the 5.5x boss keeps the
     * same physical gait proportions.
     */
    private static final double STEP_TRIGGER_DISTANCE =
            0.46;

    private static final double STEP_LEAD_DISTANCE =
            0.34;

    private static final double STEP_HEIGHT =
            0.24;

    private static final int LIFT_TICKS =
            2;

    private static final int SWING_TICKS =
            3;

    private static final int LOWER_TICKS =
            2;

    private final World world;

    /*
     * Foot anchor in the original Crawler model's local space.
     */
    private final Vector localFootAnchor;

    private final double modelScale;

    private State state =
            State.PLANTED;

    private Location plantedFoot;

    private Location stepStart;

    private Location stepTarget;

    private Location currentFoot;

    private int stateTick;

    /*
     * Surface normal from the previous tick.
     * A floor is (0, 1, 0); a wall can be +/-X or +/-Z.
     * The Great Crawler can use an arbitrary radial normal
     * while crawling around its spherical path.
     */
    private Vector currentSurfaceNormal =
            new Vector(
                    0,
                    1,
                    0
            );

    public CrawlerLeg(
            World world,
            Vector localFootAnchor,
            double modelScale
    ) {

        this.world =
                world;

        this.localFootAnchor =
                localFootAnchor.clone();

        this.modelScale =
                modelScale;
    }

    /*
     * ========================================
     * INITIALIZE
     * ========================================
     */

    public void initialize(
            Location bodyRoot,
            Quaternionf bodyRotation,
            Vector surfaceNormal,
            boolean terrainSnap
    ) {

        currentSurfaceNormal =
                normalizedOrUp(
                        surfaceNormal
                );

        Location natural =
                getNaturalFootPosition(
                        bodyRoot,
                        bodyRotation
                );

        if (terrainSnap) {

            natural =
                    snapToSurface(
                            natural,
                            currentSurfaceNormal
                    );
        }

        plantedFoot =
                natural.clone();

        currentFoot =
                natural.clone();

        stepStart =
                null;

        stepTarget =
                null;

        state =
                State.PLANTED;

        stateTick =
                0;
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick(
            Location bodyRoot,
            Vector bodyMovement,
            boolean allowNewStep,
            Quaternionf bodyRotation,
            Vector surfaceNormal,
            boolean terrainSnap
    ) {

        Vector newNormal =
                normalizedOrUp(
                        surfaceNormal
                );

        /*
         * When a spider transfers from floor -> wall or
         * wall -> floor, its entire support plane changes.
         *
         * Replant once on that new plane. From that point on,
         * the feet again behave exactly like Walker feet:
         * planted means planted, not sliding.
         */
        if (newNormal.dot(
                currentSurfaceNormal
        )
                <
                0.80) {

            initialize(
                    bodyRoot,
                    bodyRotation,
                    newNormal,
                    terrainSnap
            );

            return;
        }

        currentSurfaceNormal =
                newNormal;

        /*
         * ========================================
         * PLANTED
         * ========================================
         */

        if (state
                ==
                State.PLANTED) {

            /*
             * EXACTLY like WalkerLeg:
             * never slide a planted foot.
             */
            currentFoot =
                    plantedFoot.clone();

            if (!allowNewStep) {
                return;
            }

            Location natural =
                    getNaturalFootPosition(
                            bodyRoot,
                            bodyRotation
                    );

            double surfaceLag =
                    distanceAlongSurface(
                            plantedFoot,
                            natural,
                            currentSurfaceNormal
                    );

            if (surfaceLag
                    >=
                    STEP_TRIGGER_DISTANCE
                            *
                            modelScale) {

                beginStep(
                        bodyRoot,
                        bodyMovement,
                        bodyRotation,
                        currentSurfaceNormal,
                        terrainSnap
                );
            }

            return;
        }

        /*
         * ========================================
         * LIFTING
         * ========================================
         */

        if (state
                ==
                State.LIFTING) {

            stateTick++;

            double t =
                    smoothStep(
                            stateTick
                                    /
                                    (double)
                                            LIFT_TICKS
                    );

            Location raisedStart =
                    raisedPoint(
                            stepStart,
                            currentSurfaceNormal
                    );

            currentFoot =
                    interpolate(
                            stepStart,
                            raisedStart,
                            t
                    );

            if (stateTick
                    >=
                    LIFT_TICKS) {

                state =
                        State.SWINGING;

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

        if (state
                ==
                State.SWINGING) {

            stateTick++;

            double t =
                    smoothStep(
                            stateTick
                                    /
                                    (double)
                                            SWING_TICKS
                    );

            Location raisedStart =
                    raisedPoint(
                            stepStart,
                            currentSurfaceNormal
                    );

            Location raisedTarget =
                    raisedPoint(
                            stepTarget,
                            currentSurfaceNormal
                    );

            currentFoot =
                    interpolate(
                            raisedStart,
                            raisedTarget,
                            t
                    );

            if (stateTick
                    >=
                    SWING_TICKS) {

                state =
                        State.LOWERING;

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

        stateTick++;

        double t =
                smoothStep(
                        stateTick
                                /
                                (double)
                                        LOWER_TICKS
                );

        Location raisedTarget =
                raisedPoint(
                        stepTarget,
                        currentSurfaceNormal
                );

        currentFoot =
                interpolate(
                        raisedTarget,
                        stepTarget,
                        t
                );

        if (stateTick
                >=
                LOWER_TICKS) {

            plantedFoot =
                    stepTarget.clone();

            currentFoot =
                    plantedFoot.clone();

            state =
                    State.PLANTED;

            stateTick =
                    0;
        }
    }

    /*
     * ========================================
     * BEGIN STEP
     * ========================================
     */

    private void beginStep(
            Location bodyRoot,
            Vector bodyMovement,
            Quaternionf bodyRotation,
            Vector surfaceNormal,
            boolean terrainSnap
    ) {

        stepStart =
                plantedFoot.clone();

        Location target =
                getNaturalFootPosition(
                        bodyRoot,
                        bodyRotation
                );

        /*
         * WalkerLeg adds a forward lead.
         *
         * For Crawlers we do the same thing, except movement
         * is projected onto whatever surface the spider is
         * currently attached to.
         */
        Vector lead =
                bodyMovement.clone();

        double normalComponent =
                lead.dot(
                        surfaceNormal
                );

        lead.subtract(
                surfaceNormal.clone()
                        .multiply(
                                normalComponent
                        )
        );

        if (lead.lengthSquared()
                >
                0.0001) {

            lead.normalize()
                    .multiply(
                            STEP_LEAD_DISTANCE
                                    *
                                    modelScale
                    );

            target.add(
                    lead
            );
        }

        if (terrainSnap) {

            target =
                    snapToSurface(
                            target,
                            surfaceNormal
                    );
        }

        stepTarget =
                target;

        state =
                State.LIFTING;

        stateTick =
                0;
    }

    /*
     * ========================================
     * MODEL OFFSET
     * ========================================
     *
     * Same contract as WalkerLeg#getModelOffset().
     *
     * CrawlerManager takes this ONE foot offset and applies
     * progressively less of it as the visible pieces approach
     * the hip.
     */

    public Vector getModelOffset(
            Location bodyRoot,
            Quaternionf bodyRotation
    ) {

        if (currentFoot
                ==
                null) {

            return new Vector();
        }

        Location natural =
                getNaturalFootPosition(
                        bodyRoot,
                        bodyRotation
                );

        return currentFoot
                .toVector()
                .subtract(
                        natural.toVector()
                );
    }

    public boolean isStepping() {

        return state
                !=
                State.PLANTED;
    }

    /*
     * ========================================
     * NATURAL FOOT POSITION
     * ========================================
     */

    private Location getNaturalFootPosition(
            Location root,
            Quaternionf bodyRotation
    ) {

        Vector3f local =
                new Vector3f(
                        (float) (
                                localFootAnchor.getX()
                                        *
                                        modelScale
                        ),
                        (float) (
                                localFootAnchor.getY()
                                        *
                                        modelScale
                        ),
                        (float) (
                                localFootAnchor.getZ()
                                        *
                                        modelScale
                        )
                );

        bodyRotation.transform(
                local
        );

        return root.clone()
                .add(
                        local.x,
                        local.y,
                        local.z
                );
    }

    /*
     * ========================================
     * TERRAIN / WALL CONTACT
     * ========================================
     */

    private Location snapToSurface(
            Location candidate,
            Vector normal
    ) {

        Vector n =
                normalizedOrUp(
                        normal
                );

        /*
         * Search inward from the candidate foot toward the
         * supporting block. This works for floors and all
         * four vertical wall directions.
         */
        for (double distance = 0.10;
             distance <= 2.60 * modelScale + 0.35;
             distance += 0.25) {

            Location sample =
                    candidate.clone()
                            .subtract(
                                    n.clone()
                                            .multiply(
                                                    distance
                                            )
                            );

            Block block =
                    world.getBlockAt(
                            sample
                    );

            if (!block.getType()
                    .isSolid()) {

                continue;
            }

            Location snapped =
                    candidate.clone();

            /*
             * Put the logical foot exactly on the exposed
             * face of that block.
             */
            if (Math.abs(
                    n.getY()
            )
                    >
                    0.80) {

                if (n.getY()
                        >
                        0) {

                    snapped.setY(
                            block.getY()
                                    +
                                    1.0
                    );

                } else {

                    snapped.setY(
                            block.getY()
                    );
                }

            } else if (Math.abs(
                    n.getX()
            )
                    >
                    0.80) {

                if (n.getX()
                        >
                        0) {

                    snapped.setX(
                            block.getX()
                                    +
                                    1.0
                    );

                } else {

                    snapped.setX(
                            block.getX()
                    );
                }

            } else if (Math.abs(
                    n.getZ()
            )
                    >
                    0.80) {

                if (n.getZ()
                        >
                        0) {

                    snapped.setZ(
                            block.getZ()
                                    +
                                    1.0
                    );

                } else {

                    snapped.setZ(
                            block.getZ()
                    );
                }
            }

            return snapped;
        }

        return candidate;
    }

    /*
     * ========================================
     * HELPERS
     * ========================================
     */

    private Location raisedPoint(
            Location base,
            Vector normal
    ) {

        return base.clone()
                .add(
                        normalizedOrUp(
                                normal
                        )
                                .multiply(
                                        STEP_HEIGHT
                                                *
                                                modelScale
                                )
                );
    }

    private double distanceAlongSurface(
            Location first,
            Location second,
            Vector normal
    ) {

        Vector difference =
                first.toVector()
                        .subtract(
                                second.toVector()
                        );

        Vector n =
                normalizedOrUp(
                        normal
                );

        double normalComponent =
                difference.dot(
                        n
                );

        difference.subtract(
                n.multiply(
                        normalComponent
                )
        );

        return difference.length();
    }

    private Location interpolate(
            Location start,
            Location end,
            double t
    ) {

        return new Location(
                world,
                lerp(
                        start.getX(),
                        end.getX(),
                        t
                ),
                lerp(
                        start.getY(),
                        end.getY(),
                        t
                ),
                lerp(
                        start.getZ(),
                        end.getZ(),
                        t
                )
        );
    }

    private Vector normalizedOrUp(
            Vector value
    ) {

        if (value == null
                ||
                value.lengthSquared()
                        <
                        0.000001) {

            return new Vector(
                    0,
                    1,
                    0
            );
        }

        return value.clone()
                .normalize();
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
}

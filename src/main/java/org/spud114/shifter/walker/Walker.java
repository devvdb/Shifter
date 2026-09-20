package org.spud114.shifter.walker;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.spud114.shifter.walker.combat.WalkerCombat;
import org.spud114.shifter.Shifter;

public class Walker {

    private static final double CORE_X =
            -50.5625;

    private static final double CORE_Y =
            51.6875;

    private static final double CORE_Z =
            1.125;

    private static final double PLAYER_HEIGHT_ABOVE_CORE =
            40.0;

    /*
     * 1000 blocks per minute.
     */
    private static final double MOVE_SPEED =
            1000.0 / 60.0 / 20.0;

    private static final double MAX_PLAYER_HORIZONTAL_CORRECTION =
            0.20;

    private static final double MAX_PLAYER_VERTICAL_CORRECTION =
            0.25;

    private static final double BODY_CLEARANCE_ABOVE_FEET =
            0.0;

    private static final double MAX_BODY_VERTICAL_SPEED =
            0.35;

    /*
     * Physical turning speed.
     *
     * Camera can turn faster than the legs.
     */
    private static final double MAX_MODEL_YAW_CHANGE_PER_TICK =
            4.0;

    /*
     * ========================================
     * IMPORTANT MODEL ORIENTATION
     * ========================================
     *
     * In the ORIGINAL model:
     *
     * LEG A + LEG B = FRONT
     * LEG C         = BACK
     *
     * Those two front legs point toward model -Z.
     *
     * Minecraft yaw 0 faces +Z.
     *
     * Therefore there is a 180-degree difference
     * between Minecraft's forward axis and the
     * Shifter model's original forward axis.
     */
    private static final double MODEL_FORWARD_OFFSET_DEGREES =
            180.0;

    private final Player player;

    private final Shifter plugin;

    private final boolean utilityMode;

    private final double modelScale;

    private final WalkerModel model;

    private final WalkerLeg legA;
    private final WalkerLeg legB;
    private final WalkerLeg legC;

    private final WalkerCombat combat;

    /*
     * Called after the core-death cinematic has finished
     * and the visual Shifter has disappeared.
     */
    private final Runnable defeatCompleteCallback;

    private int nextLegIndex =
            0;

    private Location rootLocation;

    private final float originalWalkSpeed;

    /*
     * Camera yaw at the instant /shift starts.
     */
    private final float initialCameraYaw;

    /*
     * Current physical rotation of the entire
     * three-leg assembly.
     */
    private double modelYawDegrees;

    private boolean forward;
    private boolean backward;
    private boolean left;
    private boolean right;

    public Walker(
            Player player
    ) {

        this(
                player,
                () -> {
                }
        );
    }

    public Walker(
            Player player,
            Runnable defeatCompleteCallback
    ) {

        this.player =
                player;

        this.plugin =
                JavaPlugin.getPlugin(
                        Shifter.class
                );

        this.utilityMode =
                plugin.getStoryArcManager()
                        .isPostArcOne();

        this.modelScale =
                utilityMode
                        ?
                        0.80
                        :
                        1.00;

        this.defeatCompleteCallback =
                defeatCompleteCallback != null
                        ?
                        defeatCompleteCallback
                        :
                        () -> {
                        };

        originalWalkSpeed =
                player.getWalkSpeed();

        initialCameraYaw =
                player.getLocation()
                        .getYaw();

        /*
         * Start with the model's FRONT pointing toward
         * the player's initial camera direction.
         *
         * Because model front is -Z and Minecraft
         * forward is +Z, that requires the 180° offset.
         */
        modelYawDegrees =
                MODEL_FORWARD_OFFSET_DEGREES;

        rootLocation =
                player.getLocation()
                        .clone();

        /*
         * ========================================
         * LEGS
         * ========================================
         */

        /*
         * LEG A:
         * one of the TWO FRONT legs.
         */
        legA =
                new WalkerLeg(
                        player.getWorld(),
                        new Vector(
                                0,
                                0,
                                0
                        ),
                        modelScale
                );

        /*
         * LEG B:
         * the other FRONT leg.
         */
        legB =
                new WalkerLeg(
                        player.getWorld(),
                        new Vector(
                                -91.0,
                                0,
                                -19.8125
                        ),
                        modelScale
                );

        /*
         * LEG C:
         * the SINGLE REAR leg.
         */
        legC =
                new WalkerLeg(
                        player.getWorld(),
                        new Vector(
                                -49.25,
                                0,
                                56.0625
                        ),
                        modelScale
                );

        /*
         * IMPORTANT:
         *
         * Initialize logical feet using the SAME
         * orientation as the visible model.
         */
        legA.initialize(
                rootLocation,
                modelYawDegrees
        );

        legB.initialize(
                rootLocation,
                modelYawDegrees
        );

        legC.initialize(
                rootLocation,
                modelYawDegrees
        );

        /*
         * ========================================
         * MODEL
         * ========================================
         */

        model =
                new WalkerModel(
                        this,
                        rootLocation.clone()
                );

        snapInitialBodyHeight();

        updateModel();

        /*
         * ========================================
         * COMBAT
         * ========================================
         */

        combat =
                new WalkerCombat(
                        this,
                        model
                );

        /*
         * ========================================
         * PLAYER
         * ========================================
         */

        player.setWalkSpeed(
                0.0f
        );

        player.setGravity(
                false
        );

        player.setFallDistance(
                0
        );

        Location originalPlayerLocation =
                player.getLocation();

        Location control =
                getControlLocation();

        control.setYaw(
                originalPlayerLocation.getYaw()
        );

        control.setPitch(
                originalPlayerLocation.getPitch()
        );

        player.teleport(
                control
        );
    }

    /*
     * ========================================
     * INPUT
     * ========================================
     */

    public void setMovementInput(
            boolean forward,
            boolean backward,
            boolean left,
            boolean right
    ) {

        this.forward =
                forward;

        this.backward =
                backward;

        this.left =
                left;

        this.right =
                right;
    }

    /*
     * ========================================
     * MAIN TICK
     * ========================================
     */

    public void tick() {

        if (!player.isOnline()) {
            return;
        }

        /*
         * During the defeat cinematic the Shifter no longer
         * accepts movement/gait input. We only keep updating
         * the model so WalkerCombat's cinematic Y-offset can
         * animate the body/core.
         */
        if (combat.getPhase()
                ==
                org.spud114.shifter.walker.combat.WalkerPhase.DEFEAT_CINEMATIC) {

            forward =
                    false;
            backward =
                    false;
            left =
                    false;
            right =
                    false;

            updateModel();

            combat.tick();

            if (combat.getPhase()
                    !=
                    org.spud114.shifter.walker.combat.WalkerPhase.DEFEATED) {

                updatePlayerPosition(
                        new Vector(),
                        0.0
                );
            }

            return;
        }

        if (combat.getPhase()
                ==
                org.spud114.shifter.walker.combat.WalkerPhase.DEFEATED) {

            return;
        }

        double previousRootY =
                rootLocation.getY();

        /*
         * ========================================
         * 1. TURN WHOLE LEG ASSEMBLY
         * ========================================
         */

        updateModelYawFromCamera();

        /*
         * ========================================
         * 2. CAMERA-RELATIVE MOVEMENT
         * ========================================
         */

        Vector cameraForward =
                player.getEyeLocation()
                        .getDirection();

        cameraForward.setY(
                0
        );

        if (cameraForward.lengthSquared()
                <
                0.0001) {

            cameraForward =
                    new Vector(
                            0,
                            0,
                            1
                    );

        } else {

            cameraForward.normalize();
        }

        Vector cameraRight =
                new Vector(
                        -cameraForward.getZ(),
                        0,
                        cameraForward.getX()
                );

        Vector movement =
                new Vector();

        if (forward) {

            movement.add(
                    cameraForward
            );
        }

        if (backward) {

            movement.subtract(
                    cameraForward
            );
        }

        if (right) {

            movement.add(
                    cameraRight
            );
        }

        if (left) {

            movement.subtract(
                    cameraRight
            );
        }

        if (movement.lengthSquared()
                >
                0.0001) {

            movement.normalize()
                    .multiply(
                            MOVE_SPEED
                    );

            rootLocation.add(
                    movement.getX(),
                    0,
                    movement.getZ()
            );

        } else {

            movement.zero();
        }

        /*
         * ========================================
         * 3. PROCEDURAL GAIT
         * ========================================
         */

        updateLegGait(
                movement
        );

        /*
         * ========================================
         * 4. BODY HEIGHT
         * ========================================
         */

        updateBodyHeightFromLegs();

        double bodyVerticalMovement =
                rootLocation.getY()
                        -
                        previousRootY;

        /*
         * ========================================
         * 5. MODEL
         * ========================================
         */

        updateModel();

        /*
         * ========================================
         * 6. COMBAT
         * ========================================
         */

        combat.tick();

        /*
         * ========================================
         * 7. PLAYER
         * ========================================
         */

        updatePlayerPosition(
                movement,
                bodyVerticalMovement
        );
    }

    /*
     * ========================================
     * CAMERA -> SHIFTER FACING
     * ========================================
     */

    private void updateModelYawFromCamera() {

        float currentCameraYaw =
                player.getLocation()
                        .getYaw();

        /*
         * How far has the camera turned since
         * the player originally Shifted?
         */
        double cameraDelta =
                normalizeDegrees(
                        currentCameraYaw
                                -
                                initialCameraYaw
                );

        /*
         * ========================================
         * CORRECT FACING
         * ========================================
         *
         * Original model front:
         *
         *     LEG A       LEG B
         *        \         /
         *         \ FRONT /
         *
         *            BODY
         *
         *             |
         *           LEG C
         *            BACK
         *
         * We keep the original 180° model-forward
         * correction and add camera rotation on top.
         */
        double desiredModelYaw =
                normalizeDegrees(
                        MODEL_FORWARD_OFFSET_DEGREES
                                -
                                cameraDelta
                );

        /*
         * Shortest angular path.
         */
        double difference =
                normalizeDegrees(
                        desiredModelYaw
                                -
                                modelYawDegrees
                );

        /*
         * Don't allow fast mouse movement to fling the
         * procedural anchors huge distances instantly.
         */
        difference =
                clamp(
                        difference,
                        -MAX_MODEL_YAW_CHANGE_PER_TICK,
                        MAX_MODEL_YAW_CHANGE_PER_TICK
                );

        modelYawDegrees =
                normalizeDegrees(
                        modelYawDegrees
                                +
                                difference
                );
    }

    /*
     * ========================================
     * GAIT
     * ========================================
     */

    private void updateLegGait(
            Vector movement
    ) {

        boolean somethingIsStepping =
                legA.isStepping()
                        ||
                        legB.isStepping()
                        ||
                        legC.isStepping();

        if (somethingIsStepping) {

            legA.tick(
                    rootLocation,
                    movement,
                    legA.isStepping(),
                    modelYawDegrees
            );

            legB.tick(
                    rootLocation,
                    movement,
                    legB.isStepping(),
                    modelYawDegrees
            );

            legC.tick(
                    rootLocation,
                    movement,
                    legC.isStepping(),
                    modelYawDegrees
            );

            return;
        }

        WalkerLeg candidate =
                getLegByIndex(
                        nextLegIndex
                );

        candidate.tick(
                rootLocation,
                movement,
                true,
                modelYawDegrees
        );

        for (int i = 0;
             i < 3;
             i++) {

            if (i ==
                    nextLegIndex) {

                continue;
            }

            getLegByIndex(
                    i
            ).tick(
                    rootLocation,
                    movement,
                    false,
                    modelYawDegrees
            );
        }

        nextLegIndex =
                (
                        nextLegIndex
                                +
                                1
                )
                        % 3;
    }

    /*
     * ========================================
     * INITIAL TERRAIN HEIGHT
     * ========================================
     */

    private void snapInitialBodyHeight() {

        Location footA =
                legA.getCurrentFoot();

        Location footB =
                legB.getCurrentFoot();

        Location footC =
                legC.getCurrentFoot();

        if (footA == null
                ||
                footB == null
                ||
                footC == null) {

            return;
        }

        double highestFootY =
                Math.max(
                        footA.getY(),
                        Math.max(
                                footB.getY(),
                                footC.getY()
                        )
                );

        rootLocation.setY(
                highestFootY
                        +
                        BODY_CLEARANCE_ABOVE_FEET
        );
    }

    /*
     * ========================================
     * BODY TERRAIN FOLLOW
     * ========================================
     */

    private void updateBodyHeightFromLegs() {

        Location footA =
                legA.getCurrentFoot();

        Location footB =
                legB.getCurrentFoot();

        Location footC =
                legC.getCurrentFoot();

        if (footA == null
                ||
                footB == null
                ||
                footC == null) {

            return;
        }

        double highestFootY =
                Math.max(
                        footA.getY(),
                        Math.max(
                                footB.getY(),
                                footC.getY()
                        )
                );

        double desiredRootY =
                highestFootY
                        +
                        BODY_CLEARANCE_ABOVE_FEET;

        double difference =
                desiredRootY
                        -
                        rootLocation.getY();

        difference =
                clamp(
                        difference,
                        -MAX_BODY_VERTICAL_SPEED,
                        MAX_BODY_VERTICAL_SPEED
                );

        rootLocation.add(
                0,
                difference,
                0
        );
    }

    /*
     * ========================================
     * MODEL
     * ========================================
     */

    private void updateModel() {

        Vector legAOffset =
                legA.getModelOffset(
                        rootLocation,
                        modelYawDegrees
                );

        Vector legBOffset =
                legB.getModelOffset(
                        rootLocation,
                        modelYawDegrees
                );

        Vector legCOffset =
                legC.getModelOffset(
                        rootLocation,
                        modelYawDegrees
                );

        model.update(
                rootLocation,
                legAOffset,
                legBOffset,
                legCOffset,
                modelYawDegrees
        );
    }

    /*
     * ========================================
     * PLAYER FOLLOW
     * ========================================
     */

    private void updatePlayerPosition(
            Vector walkerMovement,
            double bodyVerticalMovement
    ) {

        Location target =
                getControlLocation();

        Location current =
                player.getLocation();

        Vector difference =
                target.toVector()
                        .subtract(
                                current.toVector()
                        );

        Vector horizontalCorrection =
                new Vector(
                        difference.getX(),
                        0,
                        difference.getZ()
                );

        if (horizontalCorrection.lengthSquared()
                >
                MAX_PLAYER_HORIZONTAL_CORRECTION
                        *
                        MAX_PLAYER_HORIZONTAL_CORRECTION) {

            horizontalCorrection.normalize()
                    .multiply(
                            MAX_PLAYER_HORIZONTAL_CORRECTION
                    );
        }

        double verticalCorrection =
                clamp(
                        difference.getY(),
                        -MAX_PLAYER_VERTICAL_CORRECTION,
                        MAX_PLAYER_VERTICAL_CORRECTION
                );

        Vector playerVelocity =
                walkerMovement.clone()
                        .add(
                                horizontalCorrection
                        );

        playerVelocity.setY(
                bodyVerticalMovement
                        +
                        verticalCorrection
        );

        Vector horizontalVelocity =
                new Vector(
                        playerVelocity.getX(),
                        0,
                        playerVelocity.getZ()
                );

        double maximumHorizontal =
                MOVE_SPEED
                        +
                        MAX_PLAYER_HORIZONTAL_CORRECTION;

        if (horizontalVelocity.lengthSquared()
                >
                maximumHorizontal
                        *
                        maximumHorizontal) {

            horizontalVelocity.normalize()
                    .multiply(
                            maximumHorizontal
                    );

            playerVelocity.setX(
                    horizontalVelocity.getX()
            );

            playerVelocity.setZ(
                    horizontalVelocity.getZ()
            );
        }

        player.setVelocity(
                playerVelocity
        );

        player.setFallDistance(
                0
        );
    }

    private WalkerLeg getLegByIndex(
            int index
    ) {

        return switch (index) {

            case 0 ->
                    legA;

            case 1 ->
                    legB;

            default ->
                    legC;
        };
    }

    /*
     * ========================================
     * BODY / CONTROL POSITIONS
     * ========================================
     */

    public Location getHeavyCoreLocation() {

        return rootLocation
                .clone()
                .add(
                        CORE_X * modelScale,
                        CORE_Y * modelScale,
                        CORE_Z * modelScale
                );
    }

    public Location getControlLocation() {

        return getHeavyCoreLocation()
                .add(
                        0,
                        PLAYER_HEIGHT_ABOVE_CORE * modelScale,
                        0
                );
    }

    public boolean isUtilityMode() {

        return utilityMode;
    }

    public double getModelScale() {

        return modelScale;
    }

    /**
     * Passenger viewing point for the smaller Arc-2/3 Walker.
     */
    public Location getRideLocation() {

        Location core =
                getHeavyCoreLocation();

        return core.add(
                0,
                (15.0 * modelScale) / 2.0 + 3.0,
                0
        );
    }

    /**
     * Safe center-ground location used when a rider dismounts or the
     * owner unshifts.
     */
    public Location getSafeGroundLocation() {

        Location center =
                getHeavyCoreLocation();

        int x =
                center.getBlockX();

        int z =
                center.getBlockZ();

        int y =
                center.getWorld()
                        .getHighestBlockAt(
                                x,
                                z
                        )
                        .getY()
                        +
                        1;

        return new Location(
                center.getWorld(),
                x + 0.5,
                y,
                z + 0.5,
                player.getLocation().getYaw(),
                0.0f
        );
    }

    public Player getPlayer() {

        return player;
    }

    public WalkerModel getModel() {

        return model;
    }

    public WalkerCombat getCombat() {

        return combat;
    }

    public WalkerLeg getLegA() {

        return legA;
    }

    public WalkerLeg getLegB() {

        return legB;
    }

    public WalkerLeg getLegC() {

        return legC;
    }

    public Location getRootLocation() {

        return rootLocation.clone();
    }

    public double getModelYawDegrees() {

        return modelYawDegrees;
    }

    public float getOriginalWalkSpeed() {

        return originalWalkSpeed;
    }

    /*
     * Called by WalkerCombat after the visual defeat
     * cinematic is complete.
     */
    public void completeDefeatCinematic() {

        defeatCompleteCallback.run();
    }

    /*
     * Cleanup used when transitioning into the Herobrine
     * finale. Unlike normal remove(), this deliberately
     * does NOT restore movement/gravity because FinaleManager
     * owns the player until Herobrine is defeated.
     */
    public void finishForFinale() {

        forward =
                false;
        backward =
                false;
        left =
                false;
        right =
                false;

        if (plugin.getWalkerRideManager() != null) {

            plugin.getWalkerRideManager()
                    .releaseRiders(
                            this
                    );
        }

        combat.remove();
        model.remove();
    }

    /*
     * ========================================
     * REMOVE
     * ========================================
     */

    public void remove() {

        forward =
                false;

        backward =
                false;

        left =
                false;

        right =
                false;

        if (plugin.getWalkerRideManager() != null) {

            plugin.getWalkerRideManager()
                    .releaseRiders(
                            this
                    );
        }

        combat.remove();

        model.remove();

        player.setWalkSpeed(
                originalWalkSpeed
        );

        player.setGravity(
                true
        );

        player.setVelocity(
                new Vector(
                        0,
                        -0.15,
                        0
                )
        );

        player.setFallDistance(
                0
        );
    }

    /*
     * ========================================
     * UTILITIES
     * ========================================
     */

    private double clamp(
            double value,
            double minimum,
            double maximum
    ) {

        return Math.max(
                minimum,
                Math.min(
                        maximum,
                        value
                )
        );
    }

    private double normalizeDegrees(
            double degrees
    ) {

        degrees %= 360.0;

        if (degrees > 180.0) {

            degrees -=
                    360.0;
        }

        if (degrees < -180.0) {

            degrees +=
                    360.0;
        }

        return degrees;
    }
}
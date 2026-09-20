package org.spud114.shifter.walker;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Slab;
import org.bukkit.block.data.type.Wall;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class WalkerModel {

    /*
     * ========================================
     * ROTATION PIVOT
     * ========================================
     */

    private static final double MODEL_PIVOT_X =
            -43.0625;

    private static final double MODEL_PIVOT_Z =
            8.625;

    private enum PartGroup {

        BODY,

        LEG_A,

        LEG_B,

        LEG_C
    }

    /*
     * ========================================
     * MODEL PART
     * ========================================
     */

    private static class ModelPart {

        private final BlockDisplay display;

        private final Vector3f originalTranslation;

        private final Vector3f originalScale;

        private final float originalYaw;

        private final PartGroup group;

        private final boolean damageable;

        /*
         * ========================================
         * LEG ARTICULATION POSITION
         * ========================================
         *
         * -1 = body / not articulated
         *
         * 0.00 = bottom / foot
         * 0.25
         * 0.50
         * 0.75
         * 1.00 = upper / hip
         *
         * This DOES NOT resize the block.
         *
         * It controls how much of the foot's procedural
         * offset that piece receives.
         */
        private final double legChainPosition;

        /*
         * Current effective yaw for combat geometry.
         */
        private float currentYaw;

        private ModelPart(
                BlockDisplay display,
                Vector3f originalTranslation,
                Vector3f originalScale,
                float originalYaw,
                PartGroup group,
                boolean damageable,
                double legChainPosition
        ) {

            this.display =
                    display;

            this.originalTranslation =
                    new Vector3f(
                            originalTranslation
                    );

            this.originalScale =
                    new Vector3f(
                            originalScale
                    );

            this.originalYaw =
                    originalYaw;

            this.group =
                    group;

            this.damageable =
                    damageable;

            this.legChainPosition =
                    legChainPosition;

            this.currentYaw =
                    originalYaw;
        }
    }

    /*
     * ========================================
     * COMBAT PART
     * ========================================
     */

    public static class CombatPart {

        private final ModelPart part;

        private final int legIndex;

        private final boolean core;

        private CombatPart(
                ModelPart part,
                int legIndex,
                boolean core
        ) {

            this.part =
                    part;

            this.legIndex =
                    legIndex;

            this.core =
                    core;
        }

        public Location getDisplayAnchorLocation() {

            return part.display
                    .getLocation()
                    .clone();
        }

        public Location getLocation() {

            Location anchor =
                    part.display
                            .getLocation();

            double radians =
                    Math.toRadians(
                            part.currentYaw
                    );

            double cos =
                    Math.cos(
                            radians
                    );

            double sin =
                    Math.sin(
                            radians
                    );

            double halfX =
                    part.originalScale.x
                            /
                            2.0;

            double halfZ =
                    part.originalScale.z
                            /
                            2.0;

            double centerX =
                    halfX * cos
                            +
                            halfZ * sin;

            double centerZ =
                    -halfX * sin
                            +
                            halfZ * cos;

            Location center =
                    anchor.clone()
                            .add(
                                    centerX,
                                    0,
                                    centerZ
                            );

            /*
             * WalkerCombat expects a synthetic lower
             * corner and adds width/2 itself.
             */
            return center.subtract(
                    getScaleX()
                            /
                            2.0,
                    0,
                    getScaleZ()
                            /
                            2.0
            );
        }

        public float getScaleX() {

            double radians =
                    Math.toRadians(
                            part.currentYaw
                    );

            double cos =
                    Math.abs(
                            Math.cos(
                                    radians
                            )
                    );

            double sin =
                    Math.abs(
                            Math.sin(
                                    radians
                            )
                    );

            return (float) (
                    part.originalScale.x
                            *
                            cos
                            +
                            part.originalScale.z
                                    *
                                    sin
            );
        }

        public float getScaleY() {

            return part.originalScale.y;
        }

        public float getScaleZ() {

            double radians =
                    Math.toRadians(
                            part.currentYaw
                    );

            double cos =
                    Math.abs(
                            Math.cos(
                                    radians
                            )
                    );

            double sin =
                    Math.abs(
                            Math.sin(
                                    radians
                            )
                    );

            return (float) (
                    part.originalScale.x
                            *
                            sin
                            +
                            part.originalScale.z
                                    *
                                    cos
            );
        }

        public int getLegIndex() {

            return legIndex;
        }

        public boolean isCore() {

            return core;
        }

        public boolean isVisualAlive() {

            return !part.display
                    .isDead();
        }

        public void removeVisual() {

            if (!part.display
                    .isDead()) {

                part.display.remove();
            }
        }
    }

    private final Walker walker;

    private final double modelScale;

    private final List<ModelPart> parts =
            new ArrayList<>();

    private final List<CombatPart> combatParts =
            new ArrayList<>();

    /*
     * Temporary Y offset applied to BODY-group parts only.
     *
     * Phase 2 uses this for the rapid ground-pound slam,
     * and the defeat cinematic uses it to launch the
     * remaining body/core into the sky.
     */
    private double combatBodyVerticalOffset =
            0.0;

    public WalkerModel(
            Walker walker,
            Location root
    ) {

        this.walker =
                walker;

        this.modelScale =
                walker.getModelScale();

        spawnModel(
                root
        );
    }

    /*
     * ========================================
     * MODEL
     * ========================================
     */

    private void spawnModel(
            Location root
    ) {

        /*
         * ========================================
         * LEG A
         *
         * Bottom -> top:
         *
         * 0.00
         * 0.25
         * 0.50
         * 0.75
         * 1.00
         * ========================================
         */

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        0f,
                        0f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                0.00
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -6.0625f,
                        14f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                0.25
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -13.1875f,
                        27.625f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                0.50
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -25.25f,
                        37.375f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                0.75
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -33.625f,
                        27.8125f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                1.00
        );

        /*
         * ========================================
         * LEG B
         * ========================================
         */

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -80.0625f,
                        0f,
                        -30.375f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                -45f,
                PartGroup.LEG_B,
                0.00
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -74.184375f,
                        14f,
                        -24.496875f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                -45f,
                PartGroup.LEG_B,
                0.25
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -67.909375f,
                        27.625f,
                        -18.221875f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                -45f,
                PartGroup.LEG_B,
                0.50
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -62.42875f,
                        37.375f,
                        -12.74125f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                -45f,
                PartGroup.LEG_B,
                0.75
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -55.844375f,
                        27.8125f,
                        -6.156875f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                -45f,
                PartGroup.LEG_B,
                1.00
        );

        /*
         * ========================================
         * LEG C
         * ========================================
         */

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -49.25f,
                        0f,
                        56.0625f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                90f,
                PartGroup.LEG_C,
                0.00
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -49.25f,
                        14f,
                        47.749375f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                90f,
                PartGroup.LEG_C,
                0.25
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -49.25f,
                        27.625f,
                        38.875625f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                90f,
                PartGroup.LEG_C,
                0.50
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -49.25f,
                        37.375f,
                        31.124375f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                90f,
                PartGroup.LEG_C,
                0.75
        );

        addLegSegment(
                root,
                Material.NETHERITE_BLOCK,
                new Vector3f(
                        -49.25f,
                        27.8125f,
                        21.8125f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                90f,
                PartGroup.LEG_C,
                1.00
        );

        /*
         * ========================================
         * FOOT DECORATIONS
         *
         * These stay fully attached to the FOOT,
         * therefore chainPosition = 0.
         * ========================================
         */

        addDecoration(
                root,
                createBottomSlabData(),
                new Vector3f(
                        0f,
                        0f,
                        0f
                ),
                new Vector3f(
                        16f,
                        16f,
                        16f
                ),
                0f,
                PartGroup.LEG_A,
                null,
                0.00
        );

        addDecoration(
                root,
                createBottomSlabData(),
                new Vector3f(
                        -91f,
                        0f,
                        -19.8125f
                ),
                new Vector3f(
                        16f,
                        16f,
                        16f
                ),
                45f,
                PartGroup.LEG_B,
                null,
                0.00
        );

        /*
         * ========================================
         * BODY
         * ========================================
         */

        addDecoration(
                root,
                Material.REINFORCED_DEEPSLATE
                        .createBlockData(),
                new Vector3f(
                        -51.25f,
                        34.5625f,
                        0f
                ),
                new Vector3f(
                        17f,
                        17f,
                        17f
                ),
                0f,
                PartGroup.BODY,
                new Display.Brightness(
                        5,
                        15
                ),
                -1.0
        );

        /*
         * ========================================
         * HEAVY CORE
         * ========================================
         */

        addCore(
                root,
                Material.HEAVY_CORE
                        .createBlockData(),
                new Vector3f(
                        -50.5625f,
                        51.6875f,
                        1.125f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                new Display.Brightness(
                        1,
                        15
                )
        );

        /*
         * ========================================
         * WALL DETAILS
         *
         * Walls are close to the bottom section,
         * so they follow most of the foot movement.
         * ========================================
         */

        addDecoration(
                root,
                createResinWallData(),
                new Vector3f(
                        0.875f,
                        11.1875f,
                        0f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_A,
                new Display.Brightness(
                        5,
                        15
                ),
                0.20
        );

        addDecoration(
                root,
                createResinWallData(),
                new Vector3f(
                        -49.25f,
                        11.1875f,
                        40.0625f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                0f,
                PartGroup.LEG_C,
                new Display.Brightness(
                        5,
                        15
                ),
                0.20
        );

        addDecoration(
                root,
                createResinWallData(),
                new Vector3f(
                        -90.375f,
                        11.1875f,
                        -19.625f
                ),
                new Vector3f(
                        15f,
                        15f,
                        15f
                ),
                45f,
                PartGroup.LEG_B,
                new Display.Brightness(
                        5,
                        15
                ),
                0.20
        );
    }

    /*
     * ========================================
     * ADD DAMAGEABLE LEG SEGMENT
     * ========================================
     */

    private void addLegSegment(
            Location root,
            Material material,
            Vector3f translation,
            Vector3f scale,
            float yaw,
            PartGroup group,
            double chainPosition
    ) {

        ModelPart part =
                addPart(
                        root,
                        material.createBlockData(),
                        translation,
                        scale,
                        yaw,
                        group,
                        true,
                        new Display.Brightness(
                                15,
                                15
                        ),
                        chainPosition
                );

        combatParts.add(
                new CombatPart(
                        part,
                        getLegIndex(
                                group
                        ),
                        false
                )
        );
    }

    /*
     * ========================================
     * ADD CORE
     * ========================================
     */

    private void addCore(
            Location root,
            BlockData blockData,
            Vector3f translation,
            Vector3f scale,
            float yaw,
            Display.Brightness brightness
    ) {

        ModelPart part =
                addPart(
                        root,
                        blockData,
                        translation,
                        scale,
                        yaw,
                        PartGroup.BODY,
                        true,
                        brightness,
                        -1.0
                );

        part.display.setGlowing(
                true
        );

        part.display.setGlowColorOverride(
                Color.RED
        );

        combatParts.add(
                new CombatPart(
                        part,
                        -1,
                        true
                )
        );
    }

    /*
     * ========================================
     * ADD DECORATION
     * ========================================
     */

    private void addDecoration(
            Location root,
            BlockData blockData,
            Vector3f translation,
            Vector3f scale,
            float yaw,
            PartGroup group,
            Display.Brightness brightness,
            double chainPosition
    ) {

        addPart(
                root,
                blockData,
                translation,
                scale,
                yaw,
                group,
                false,
                brightness,
                chainPosition
        );
    }

    /*
     * ========================================
     * GENERIC PART
     * ========================================
     */

    private ModelPart addPart(
            Location root,
            BlockData blockData,
            Vector3f translation,
            Vector3f scale,
            float yaw,
            PartGroup group,
            boolean damageable,
            Display.Brightness brightness,
            double chainPosition
    ) {

        BlockDisplay display =
                (BlockDisplay)
                        root.getWorld()
                                .spawnEntity(
                                        root,
                                        EntityType.BLOCK_DISPLAY
                                );

        display.setBlock(
                blockData
        );

        if (brightness != null) {

            display.setBrightness(
                    brightness
            );
        }

        display.setTeleportDuration(
                0
        );

        Vector3f scaledTranslation =
                new Vector3f(
                        translation
                )
                        .mul(
                                (float)
                                        modelScale
                        );

        Vector3f scaledScale =
                new Vector3f(
                        scale
                )
                        .mul(
                                (float)
                                        modelScale
                        );

        ModelPart part =
                new ModelPart(
                        display,
                        scaledTranslation,
                        scaledScale,
                        yaw,
                        group,
                        damageable,
                        chainPosition
                );

        parts.add(
                part
        );

        return part;
    }

    /*
     * ========================================
     * EXACT BLOCK STATES
     * ========================================
     */

    private BlockData createBottomSlabData() {

        Slab slab =
                (Slab)
                        Material.POLISHED_DEEPSLATE_SLAB
                                .createBlockData();

        slab.setType(
                Slab.Type.BOTTOM
        );

        return slab;
    }

    private BlockData createResinWallData() {

        Wall wall =
                (Wall)
                        Material.RESIN_BRICK_WALL
                                .createBlockData();

        wall.setUp(
                true
        );

        return wall;
    }

    /*
     * ========================================
     * UPDATE
     * ========================================
     *
     * THIS IS THE ARTICULATION FIX.
     */

    public void update(
            Location root,
            Vector legAOffset,
            Vector legBOffset,
            Vector legCOffset,
            double modelYawDegrees
    ) {

        for (ModelPart part :
                parts) {

            if (part.display.isDead()) {
                continue;
            }

            /*
             * Body/head do NOT rotate with the legs.
             */
            boolean legPart =
                    part.group
                            !=
                            PartGroup.BODY;

            double groupYaw =
                    legPart
                            ?
                            modelYawDegrees
                            :
                            0.0;

            /*
             * Rotate the ORIGINAL part position around
             * the common Shifter body pivot.
             *
             * All pieces in a leg still rotate together.
             */
            Vector3f rotatedTranslation =
                    rotateTranslationAroundPivot(
                            part.originalTranslation,
                            groupYaw
                    );

            /*
             * ====================================
             * LOGICAL FOOT OFFSET
             * ====================================
             */

            Vector completeLegOffset =
                    switch (part.group) {

                        case LEG_A ->
                                legAOffset;

                        case LEG_B ->
                                legBOffset;

                        case LEG_C ->
                                legCOffset;

                        case BODY ->
                                new Vector(
                                        0,
                                        0,
                                        0
                                );
                    };

            /*
             * ====================================
             * ARTICULATED OFFSET
             * ====================================
             *
             * Foot:
             *
             * chain position 0
             * receives 100% of foot offset.
             *
             * Hip:
             *
             * chain position 1
             * receives 0% of foot offset.
             *
             * Middle pieces receive progressively less.
             *
             * That keeps the top attached to the body
             * while the foot remains planted.
             */
            double offsetWeight;

            if (part.group
                    ==
                    PartGroup.BODY) {

                offsetWeight =
                        0.0;

            } else {

                offsetWeight =
                        1.0
                                -
                                clamp01(
                                        part.legChainPosition
                                );
            }

            Vector articulatedOffset =
                    completeLegOffset
                            .clone()
                            .multiply(
                                    offsetWeight
                            );

            Location location =
                    root.clone()
                            .add(
                                    rotatedTranslation.x
                                            +
                                            articulatedOffset.getX(),

                                    rotatedTranslation.y
                                            +
                                            articulatedOffset.getY()
                                            +
                                            (
                                                    part.group
                                                            ==
                                                            PartGroup.BODY
                                                            ?
                                                            combatBodyVerticalOffset
                                                            :
                                                            0.0
                                            ),

                                    rotatedTranslation.z
                                            +
                                            articulatedOffset.getZ()
                            );

            location.setYaw(
                    0
            );

            location.setPitch(
                    0
            );

            part.display.teleport(
                    location
            );

            /*
             * ====================================
             * ORIGINAL BLOCK ORIENTATION
             * +
             * WHOLE-LEG CAMERA ROTATION
             * ====================================
             *
             * SCALE NEVER CHANGES.
             */
            float finalYaw =
                    (float) (
                            part.originalYaw
                                    +
                                    groupYaw
                    );

            part.currentYaw =
                    finalYaw;

            Quaternionf rotation =
                    new Quaternionf()
                            .rotateY(
                                    (float)
                                            Math.toRadians(
                                                    finalYaw
                                            )
                            );

            part.display.setTransformation(
                    new Transformation(
                            new Vector3f(
                                    0,
                                    0,
                                    0
                            ),
                            rotation,
                            new Vector3f(
                                    part.originalScale
                            ),
                            new Quaternionf()
                    )
            );
        }
    }

    /*
     * ========================================
     * ROTATE A MODEL POSITION AS PART OF
     * ONE WHOLE LEG
     * ========================================
     */

    private Vector3f rotateTranslationAroundPivot(
            Vector3f original,
            double yawDegrees
    ) {

        if (Math.abs(
                yawDegrees
        )
                <
                0.000001) {

            return new Vector3f(
                    original
            );
        }

        double pivotX =
                MODEL_PIVOT_X
                        *
                        modelScale;

        double pivotZ =
                MODEL_PIVOT_Z
                        *
                        modelScale;

        double relativeX =
                original.x
                        -
                        pivotX;

        double relativeZ =
                original.z
                        -
                        pivotZ;

        double radians =
                Math.toRadians(
                        yawDegrees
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

        return new Vector3f(
                (float) (
                        pivotX
                                +
                                rotatedX
                ),

                original.y,

                (float) (
                        pivotZ
                                +
                                rotatedZ
                )
        );
    }

    /*
     * ========================================
     * COMBAT
     * ========================================
     */

    public List<CombatPart> getCombatParts() {

        return Collections.unmodifiableList(
                combatParts
        );
    }

    public void destroyLegDecorations(
            int legIndex
    ) {

        PartGroup target =
                switch (legIndex) {

                    case 0 ->
                            PartGroup.LEG_A;

                    case 1 ->
                            PartGroup.LEG_B;

                    case 2 ->
                            PartGroup.LEG_C;

                    default ->
                            null;
                };

        if (target == null) {
            return;
        }

        for (ModelPart part :
                parts) {

            if (part.group
                    != target) {

                continue;
            }

            /*
             * Damageable Netherite blocks remove
             * themselves when their HP hits zero.
             *
             * Here we remove only foot/wall decoration.
             */
            if (part.damageable) {
                continue;
            }

            if (!part.display.isDead()) {

                part.display.remove();
            }
        }
    }

    private int getLegIndex(
            PartGroup group
    ) {

        return switch (group) {

            case LEG_A ->
                    0;

            case LEG_B ->
                    1;

            case LEG_C ->
                    2;

            case BODY ->
                    -1;
        };
    }

    /*
     * ========================================
     * COMBAT / CINEMATIC BODY OFFSET
     * ========================================
     */

    public void setCombatBodyVerticalOffset(
            double offset
    ) {

        this.combatBodyVerticalOffset =
                offset;
    }

    public double getCombatBodyVerticalOffset() {

        return combatBodyVerticalOffset;
    }

    public void resetCombatBodyVerticalOffset() {

        combatBodyVerticalOffset =
                0.0;
    }

    /*
     * ========================================
     * CLEANUP
     * ========================================
     */

    public void remove() {

        for (ModelPart part :
                parts) {

            if (!part.display.isDead()) {

                part.display.remove();
            }
        }

        parts.clear();

        combatParts.clear();
    }

    private double clamp01(
            double value
    ) {

        return Math.max(
                0.0,
                Math.min(
                        1.0,
                        value
                )
        );
    }
}
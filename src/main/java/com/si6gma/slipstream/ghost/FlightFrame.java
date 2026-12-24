package com.si6gma.slipstream.ghost;

import net.minecraft.world.phys.Vec3;

/** Where a glider was and which way it faced at the end of one tick. Angles in degrees. */
public record FlightFrame(Vec3 position, float yaw, float pitch) {}

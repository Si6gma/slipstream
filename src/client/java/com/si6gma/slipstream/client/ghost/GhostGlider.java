package com.si6gma.slipstream.client.ghost;

import com.mojang.authlib.GameProfile;
import com.si6gma.slipstream.ghost.FlightFrame;
import java.util.UUID;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A replayed flight, as a player that exists only on this client.
 *
 * <p>Being a real player entity is the point: trails, spray, sounds, the wake and drafting all work
 * on it with no code of their own. It is invisible but not to you, which vanilla draws see through.
 */
final class GhostGlider extends RemotePlayer {

  /** Servers only hand out positive ids, so this can never belong to anything else. */
  static final int ENTITY_ID = -0x5110;

  private static final GameProfile PROFILE =
      new GameProfile(UUID.nameUUIDFromBytes("slipstream:ghost".getBytes()), "Ghost");

  private final LocalPlayer owner;
  private FlightFrame frame;

  GhostGlider(ClientLevel level, LocalPlayer owner, FlightFrame start) {
    super(level, PROFILE);
    this.owner = owner;
    this.noPhysics = true;
    setId(ENTITY_ID);
    setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
    setInvisible(true);
    frame = start;
    pose();
    setOldPosAndRot();
  }

  /** Sets where the next tick should put the ghost. */
  void moveTo(FlightFrame next) {
    frame = next;
  }

  @Override
  public void tick() {
    // Before the rest of the tick, because vanilla folds the wings by this velocity.
    setDeltaMovement(frame.position().subtract(position()));
    super.tick();
    Vec3 step = frame.position().subtract(position());
    pose();
    setDeltaMovement(step);
  }

  private void pose() {
    setPos(frame.position());
    // Unwrapped, so crossing north does not spin the ghost the long way round.
    setYRot(getYRot() + Mth.wrapDegrees(frame.yaw() - getYRot()));
    setXRot(frame.pitch());
    yHeadRot = getYRot();
    yBodyRot = getYRot();
    startFallFlying();
    setPose(Pose.FALL_FLYING);
  }

  @Override
  public PlayerSkin getSkin() {
    return owner.getSkin();
  }

  @Override
  public boolean isInvisibleTo(Player viewer) {
    return false;
  }

  @Override
  public boolean isPickable() {
    return false;
  }

  @Override
  public boolean isPushable() {
    return false;
  }
}

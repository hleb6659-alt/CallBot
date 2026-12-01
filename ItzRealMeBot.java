package me.prime.callbot;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ItzRealMeBot extends PvpBot {

    private enum Ev { NONE, BLINK, SPEAR, CART }

    private final ItemStack mace;
    private final ItemStack spear;
    private final ItemStack bow;
    private Ev ev = Ev.NONE;
    private int evT, eventTimer, burst, windCharges;
    private double peakY;

    private int blinkStage, blinkT, blinksLeft;
    private boolean hidden;
    private Location lastVisible;
    private final List<Entity> visualPearls = new ArrayList<>();

    private Arrow arrow;
    private Entity cart;
    private Location cartCenter;

    public ItzRealMeBot(CallBotPlugin plugin, BotManager manager, BotType type, UUID summoner) {
        super(plugin, manager, type, summoner);
        gapples = plugin.getConfig().getInt("bots.itzrealme.gapples", 64);
        eapples = plugin.getConfig().getInt("bots.itzrealme.enchanted-gapples", 10);
        windCharges = plugin.getConfig().getInt("bots.itzrealme.wind-charges", 64);
        pearls = 0;
        totemsLeft = 0;
        eventTimer = 400;

        helmet = armor(Material.NETHERITE_HELMET);
        chestplate = armor(Material.NETHERITE_CHESTPLATE);
        leggings = armor(Material.NETHERITE_LEGGINGS);
        boots = armor(Material.NETHERITE_BOOTS);

        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        sword.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 11.0;
        knockbackBonus = 0.6;

        ItemStack mc = new ItemStack(Material.MACE);
        mc.addUnsafeEnchantment(Enchantment.DENSITY, 2);
        mc.editMeta(m -> m.setUnbreakable(true));
        mace = mc;

        ItemStack sp = new ItemStack(Material.NETHERITE_SPEAR);
        sp.addUnsafeEnchantment(Enchantment.LUNGE, 3);
        sp.editMeta(m -> m.setUnbreakable(true));
        spear = sp;

        ItemStack bw = new ItemStack(Material.BOW);
        bw.addUnsafeEnchantment(Enchantment.FLAME, 1);
        bw.editMeta(m -> m.setUnbreakable(true));
        bow = bw;
    }

    private static ItemStack armor(Material material) {
        ItemStack it = new ItemStack(material);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.editMeta(meta -> meta.setUnbreakable(true));
        return it;
    }

    private int eventTicks() {
        return plugin.getConfig().getInt("bots.itzrealme.event-seconds", 30) * 20;
    }

    @Override
    protected double reach() {
        return plugin.getConfig().getDouble("bots.itzrealme.reach", 3.0);
    }

    @Override
    protected double speed() {
        return burst > 0 ? 0.42 : 0.3;
    }

    @Override
    protected boolean busy() {
        return ev != Ev.NONE;
    }

    @Override
    protected void afterHit() {
        burst = 10;
    }

    @Override
    public List<ItemStack> loot() {
        return List.of(plugin.pearl().create());
    }

    @Override
    protected void abortModes() {
        endEvent(true);
    }

    @Override
    protected void cleanup() {
        removeVisualPearls();
        if (arrow != null && !arrow.isDead()) {
            arrow.remove();
        }
        if (cart != null && !cart.isDead()) {
            cart.remove();
        }
        arrow = null;
        cart = null;
    }

    private void hold(Material m) {
        entity.getEquipment().setItemInMainHand(new ItemStack(m));
    }

    @Override
    protected boolean specialTick(double dist) {
        double y = entity.getLocation().getY();
        if (entity.isOnGround()) {
            peakY = y;
        } else {
            peakY = Math.max(peakY, y);
        }
        if (burst > 0) {
            burst--;
        }
        if (ev == Ev.NONE) {
            if (eventTimer > 0) {
                eventTimer--;
            }
            if (eventTimer == 0 && eatTicks == 0 && entity.isOnGround() && dist < 20) {
                startEvent();
                return true;
            }
            return false;
        }
        evT++;
        if (ev == Ev.BLINK) {
            blinkTick();
        } else if (ev == Ev.SPEAR) {
            spearTick();
        } else {
            cartTick();
        }
        return true;
    }

    private void startEvent() {
        int pick = random.nextInt(3);
        if (pick == 1 && windCharges <= 0) {
            pick = 0;
        }
        evT = 0;
        if (pick == 0) {
            ev = Ev.BLINK;
            blinkStage = 0;
            blinkT = 0;
            blinksLeft = 4 + random.nextInt(2);
        } else if (pick == 1) {
            ev = Ev.SPEAR;
        } else {
            ev = Ev.CART;
        }
    }

    private void endEvent(boolean abort) {
        if (hidden) {
            hidden = false;
            entity.setGravity(true);
            if (lastVisible != null) {
                entity.teleport(lastVisible);
            }
        }
        entity.setGravity(true);
        cleanup();
        ev = Ev.NONE;
        eventTimer = eventTicks();
        holdWeapon();
    }

    private void removeVisualPearls() {
        for (Entity p : visualPearls) {
            if (!p.isDead()) {
                p.remove();
            }
        }
        visualPearls.clear();
    }

    private void throwVisualPearl() {
        entity.swingMainHand();
        Vector d = new Vector(random.nextDouble() - 0.5, 0.9 + random.nextDouble() * 0.8,
                random.nextDouble() - 0.5).normalize().multiply(1.1);
        EnderPearl p = entity.launchProjectile(EnderPearl.class, d);
        visualPearls.add(p);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isDead()) {
                p.remove();
            }
        }, 14L);
    }

    private void blinkTick() {
        if (target == null) {
            endEvent(true);
            return;
        }
        if (blinkStage == 0) {
            holdStill();
            if (evT == 1) {
                hold(Material.ENDER_PEARL);
            }
            if (evT >= 2 && evT <= 20 && evT % 2 == 0) {
                throwVisualPearl();
            }
            if (evT >= 30) {
                removeVisualPearls();
                holdWeapon();
                hide();
                blinkStage = 2;
                blinkT = 0;
            }
            return;
        }
        blinkT++;
        if (blinkStage == 2) {
            if (blinkT >= 10) {
                appear();
                blinkStage = 1;
                blinkT = 0;
            }
            return;
        }
        holdStill();
        face(target.getLocation().add(0, 1.0, 0), 90f);
        if (blinkT == 6) {
            strike();
        }
        if (blinkT >= 30) {
            blinksLeft--;
            if (blinksLeft <= 0) {
                endEvent(false);
            } else {
                hide();
                blinkStage = 2;
                blinkT = 0;
            }
        }
    }

    private void hide() {
        lastVisible = entity.getLocation();
        effectsAt(lastVisible);
        Location h = target.getLocation().add(0, 60, 0);
        h.setY(Math.min(h.getY(), entity.getWorld().getMaxHeight() - 2));
        entity.setGravity(false);
        entity.setVelocity(new Vector(0, 0, 0));
        entity.teleport(h);
        hidden = true;
    }

    private void appear() {
        Location tl = target.getLocation();
        Location spot = null;
        for (int i = 0; i < 8 && spot == null; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            Location c = tl.clone().add(Math.cos(ang) * 2.2, 0, Math.sin(ang) * 2.2);
            Block b = c.getBlock();
            if (b.isPassable() && b.getRelative(BlockFace.UP).isPassable()
                    && !b.getRelative(BlockFace.DOWN).isPassable()) {
                spot = new Location(c.getWorld(), c.getBlockX() + 0.5, c.getBlockY(), c.getBlockZ() + 0.5);
            }
        }
        if (spot == null) {
            spot = tl.clone();
        }
        spot.setDirection(tl.toVector().subtract(spot.toVector()));
        hidden = false;
        entity.setGravity(true);
        entity.setVelocity(new Vector(0, 0, 0));
        entity.teleport(spot);
        effectsAt(spot);
    }

    private void effectsAt(Location l) {
        l.getWorld().spawnParticle(Particle.PORTAL, l.clone().add(0, 1, 0), 40, 0.3, 0.7, 0.3, 0.2);
        l.getWorld().playSound(l, "entity.enderman.teleport", SoundCategory.HOSTILE, 1f, 1f);
    }

    private void strike() {
        entity.swingMainHand();
        boolean wasBlocking = target.isBlocking();
        double hpBefore = target.getHealth() + target.getAbsorptionAmount();
        Vector prev = target.getVelocity();
        manager.markVictim(target, this);
        target.damage(meleeDamage, entity);
        if (wasBlocking && target.getHealth() + target.getAbsorptionAmount() >= hpBefore) {
            target.setVelocity(prev);
            return;
        }
        Vector kb = target.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0);
        if (kb.lengthSquared() > 1e-4) {
            kb.normalize().multiply(knockbackBonus).setY(0.1);
            target.setVelocity(target.getVelocity().add(kb));
        }
    }

    private void spearTick() {
        int n = evT;
        Location pos = entity.getLocation();
        if (n == 1) {
            hold(Material.WIND_CHARGE);
            entity.swingMainHand();
            windCharges--;
            entity.launchProjectile(WindCharge.class, new Vector(0, -1.0, 0));
        } else if (n == 3) {
            double hx = 0, hz = 0;
            if (target != null && target.getWorld() == entity.getWorld()) {
                Location tl = target.getLocation();
                double dx = tl.getX() - pos.getX();
                double dz = tl.getZ() - pos.getZ();
                double dh = Math.hypot(dx, dz);
                if (dh > 1.0) {
                    hx = dx / dh * 0.3;
                    hz = dz / dh * 0.3;
                }
            }
            entity.setVelocity(new Vector(hx, 1.25, hz));
            entity.getEquipment().setItemInMainHand(spear);
            peakY = pos.getY();
        }
        if (n < 3) {
            holdStill();
            return;
        }
        entity.setFallDistance(0f);
        if (target == null || target.getWorld() != entity.getWorld()) {
            endEvent(true);
            return;
        }
        Location aim = target.getLocation().add(0, 1.0, 0);
        double dist = pos.distance(aim);
        if (n >= 6 && dist <= 3.4) {
            entity.getEquipment().setItemInMainHand(mace);
            maceHit();
            endEvent(false);
            return;
        }
        if (n == 8 || n == 16 || n == 24) {
            Vector d = aim.toVector().subtract(pos.toVector()).normalize();
            entity.setVelocity(d.multiply(1.0));
            lookAlong(d);
            entity.swingMainHand();
            entity.getWorld().playSound(pos, "entity.player.attack.sweep", SoundCategory.HOSTILE, 1f, 1f);
        } else {
            Vector toT = new Vector(aim.getX() - pos.getX(), 0, aim.getZ() - pos.getZ());
            double dh = toT.length();
            Vector vel = entity.getVelocity();
            if (dh > 0.5) {
                toT.multiply(1.0 / dh);
                double s = Math.min(0.3, dh * 0.2 + 0.05);
                vel.setX(toT.getX() * s);
                vel.setZ(toT.getZ() * s);
                entity.setVelocity(vel);
            }
            face(aim, 60f);
        }
        if ((n > 10 && entity.isOnGround()) || n > 90) {
            endEvent(false);
        }
    }

    private void maceHit() {
        double fall = Math.min(30.0, Math.max(0.0, peakY - entity.getLocation().getY()));
        double dmg = 6.0;
        if (fall > 1.5) {
            dmg += Math.min(fall, 3.0) * 4.0
                    + Math.max(0.0, Math.min(fall - 3.0, 5.0)) * 2.0
                    + Math.max(0.0, fall - 8.0)
                    + fall * 1.0;
        }
        entity.swingMainHand();
        boolean wasBlocking = target.isBlocking();
        double hpBefore = target.getHealth() + target.getAbsorptionAmount();
        Vector prev = target.getVelocity();
        manager.markVictim(target, this);
        target.damage(dmg, entity);
        if (wasBlocking && target.getHealth() + target.getAbsorptionAmount() >= hpBefore) {
            target.setVelocity(prev);
        }
        entity.getWorld().playSound(target.getLocation(), "item.mace.smash_air", SoundCategory.PLAYERS, 1f, 1f);
        entity.setFallDistance(0f);
        peakY = entity.getLocation().getY();
        entity.setVelocity(new Vector(0, 0.3, 0));
    }

    private void cartTick() {
        int n = evT;
        if (target == null || target.getWorld() != entity.getWorld()) {
            endEvent(true);
            return;
        }
        if (n < 12) {
            holdStill();
            face(target.getLocation().add(0, 1.0, 0), 80f);
        }
        if (n == 1) {
            entity.getEquipment().setItemInMainHand(bow);
        } else if (n == 10) {
            shootArrow();
        } else if (n == 11) {
            placeCart();
        } else if (n > 11) {
            boolean done = cart == null || cart.isDead() || n > 45;
            if (!done) {
                done = arrow == null || arrow.isDead() || arrow.isInBlock()
                        || arrow.getLocation().distanceSquared(cartCenter) < 6.25;
            }
            if (done) {
                if (cart != null && !cart.isDead()) {
                    cart.remove();
                    blast(cartCenter);
                }
                endEvent(false);
            }
        }
    }

    private void shootArrow() {
        Location eye = entity.getEyeLocation();
        Location aim = target.getEyeLocation().subtract(0, 0.3, 0);
        double speed = 3.0;
        aim.add(target.getVelocity().multiply(eye.distance(aim) / speed * 0.6));
        Vector dir = aim.toVector().subtract(eye.toVector()).normalize();
        lookAlong(dir);
        arrow = entity.launchProjectile(Arrow.class, dir.clone().multiply(speed));
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setFireTicks(200);
        arrow.setCritical(true);
        entity.swingMainHand();
    }

    private void placeCart() {
        Location pred = target.getLocation().add(target.getVelocity().multiply(6));
        Block rail = null;
        for (int dy = 3; dy >= -4 && rail == null; dy--) {
            Block b = pred.getBlock().getRelative(0, dy, 0);
            if (b.isReplaceable() && !b.isLiquid() && !b.getRelative(BlockFace.DOWN).isPassable()) {
                rail = b;
            }
        }
        if (rail != null) {
            manager.tempSet(rail, Material.RAIL, 80);
            cartCenter = rail.getLocation().add(0.5, 0.1, 0.5);
        } else {
            cartCenter = target.getLocation().add(0, 0.1, 0);
        }
        cart = cartCenter.getWorld().spawnEntity(cartCenter, EntityType.TNT_MINECART);
        manager.mark(cart);
        cart.setPersistent(false);
        entity.swingMainHand();
    }

    private void blast(Location c) {
        float power = (float) plugin.getConfig().getDouble("cart-explosion-power", 4.0);
        boolean grief = plugin.getConfig().getBoolean("cart-block-damage", false);
        for (Player p : c.getWorld().getPlayers()) {
            if (validTarget(p, summoner) && p.getLocation().distanceSquared(c) < 81) {
                manager.markVictim(p, this);
            }
        }
        c.getWorld().createExplosion(c, power, false, grief, entity);
    }
}

package fr.ffaroles;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Zombie;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Toutes les compétences. Chaque type de roles.yml correspond à une méthode ci-dessous. */
public class AbilityManager {
    private record Trap(UUID owner, Location loc, double dmg, long expires) {}

    private static final Map<String, String> ALIAS = Map.of(
            "JUMP", "jump_boost",
            "SLOW", "slowness",
            "INCREASE_DAMAGE", "strength",
            "DAMAGE_RESISTANCE", "resistance");

    private final FFARoles plugin;
    private final NamespacedKey ownerKey;
    private final Map<UUID, long[]> cooldowns = new HashMap<>();
    private final Map<UUID, double[]> counters = new HashMap<>(); // [fin en ms, dégâts renvoyés]
    private final Map<UUID, List<Entity>> summons = new HashMap<>();
    private final List<Trap> traps = new ArrayList<>();
    private final Random rnd = new Random();

    public AbilityManager(FFARoles plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "owner");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickTraps, 5L, 5L);
    }

    // ------------------------------------------------------------------ lancement

    public void cast(Player p, Role role, int index) {
        Ability a = index == 1 ? role.a1() : role.a2();
        if (a == null) return;
        long now = System.currentTimeMillis();
        long[] cd = cooldowns.computeIfAbsent(p.getUniqueId(), k -> new long[2]);
        long left = cd[index - 1] - now;
        if (left > 0) {
            p.sendActionBar(Msg.c("<red>" + a.name() + " <gray>: " + String.format(Locale.ROOT, "%.1f", left / 1000.0) + "s"));
            return;
        }
        boolean ok;
        try {
            ok = run(p, a);
        } catch (Exception ex) {
            plugin.getLogger().warning("Compétence " + a.type() + " : " + ex);
            ok = false;
        }
        if (!ok) return;
        plugin.ffa().unprotect(p);
        cd[index - 1] = now + a.cooldown() * 1000L;
        p.setCooldown(index == 1 ? FFAManager.A1 : FFAManager.A2, a.cooldown() * 20);
        p.sendActionBar(Msg.c("<green>" + a.name() + " !"));
    }

    private boolean run(Player p, Ability a) {
        return switch (a.type()) {
            case "DASH" -> dash(p, a);
            case "PROJECTILE" -> projectile(p, a);
            case "AOE_BLAST" -> aoeBlast(p, a);
            case "HEAL" -> heal(p, a.d("soin", 6));
            case "SHIELD" -> shield(p, a);
            case "INVISIBILITY" -> invisibility(p, a);
            case "TELEPORT" -> teleport(p, a);
            case "BUFF" -> buff(p, a);
            case "LEAP" -> leap(p, a);
            case "TRAP" -> trap(p, a);
            case "PULL" -> pull(p, a);
            case "LIGHTNING" -> lightning(p, a);
            case "FIRE_WAVE" -> fireWave(p, a);
            case "FREEZE" -> freeze(p, a);
            case "CLONE" -> clones(p, a);
            case "SUMMON" -> summon(p, a);
            case "POISON_CLOUD" -> zone(p, a, "POISON", 0, Particle.WITCH);
            case "SLOW_FIELD" -> zone(p, a, "SLOWNESS", 2, Particle.SNOWFLAKE);
            case "LIFESTEAL" -> lifesteal(p, a);
            case "PUSH" -> push(p, a);
            case "COUNTER" -> counter(p, a);
            case "MULTISHOT" -> multishot(p, a);
            case "FLIGHT_BURST" -> flight(p, a);
            case "RANDOM_EFFECT" -> randomEffect(p, a);
            default -> {
                p.sendMessage(Msg.c("<red>Type de compétence inconnu : " + a.type()));
                yield false;
            }
        };
    }

    // ------------------------------------------------------------------ outils

    public boolean isOwnedBy(Entity mob, Entity owner) {
        if (owner == null || mob == null) return false;
        String s = mob.getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        return s != null && s.equals(owner.getUniqueId().toString());
    }

    public boolean isSummon(Entity e) {
        return e.getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING);
    }

    private boolean isTarget(Player p, Entity e) {
        if (e.equals(p) || !(e instanceof LivingEntity le) || e instanceof ArmorStand || le.isDead()) return false;
        if (e instanceof Player o && o.getGameMode() == GameMode.SPECTATOR) return false;
        return !isOwnedBy(e, p);
    }

    private List<LivingEntity> near(Player p, Location c, double r) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity le : c.getWorld().getNearbyLivingEntities(c, r)) {
            if (isTarget(p, le)) out.add(le);
        }
        return out;
    }

    private LivingEntity targetEntity(Player p, double range) {
        Location eye = p.getEyeLocation();
        RayTraceResult rr = p.getWorld().rayTraceEntities(eye, eye.getDirection(), range, 0.6, en -> isTarget(p, en));
        if (rr == null || !(rr.getHitEntity() instanceof LivingEntity le)) return null;
        return le;
    }

    private void line(Location a, Location b, Particle particle) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = Math.min(d.length(), 60);
        if (len < 0.1) return;
        d.normalize().multiply(0.5);
        Location cur = a.clone();
        for (double i = 0; i < len; i += 0.5) {
            a.getWorld().spawnParticle(particle, cur, 1, 0, 0, 0, 0);
            cur.add(d);
        }
    }

    private void snd(Location l, String key, float pitch) {
        l.getWorld().playSound(l, key, SoundCategory.PLAYERS, 1f, pitch);
    }

    private PotionEffectType type(String name) {
        String n = name.trim().toUpperCase(Locale.ROOT);
        String key = ALIAS.getOrDefault(n, n.toLowerCase(Locale.ROOT));
        return Registry.EFFECT.get(NamespacedKey.minecraft(key));
    }

    private void effect(LivingEntity t, String name, int ticks, int amp) {
        PotionEffectType ty = type(name);
        if (ty != null) t.addPotionEffect(new PotionEffect(ty, ticks, amp, false, true));
    }

    private void effectSpec(LivingEntity t, String spec, int ticks) {
        String[] s = spec.split(":");
        int amp = 0;
        if (s.length > 1) {
            try {
                amp = Integer.parseInt(s[1].trim());
            } catch (NumberFormatException ignored) {
            }
        }
        effect(t, s[0], ticks, amp);
    }

    private Vector flatDir(Player p) {
        Vector v = p.getLocation().getDirection().setY(0);
        if (v.lengthSquared() < 0.01) v = new Vector(0, 0, 1);
        return v.normalize();
    }

    // ------------------------------------------------------------------ compétences

    private boolean dash(Player p, Ability a) {
        double dmg = a.d("degats", 5);
        boolean back = a.b("bonus_dos", false);
        p.setVelocity(flatDir(p).multiply(1.9).setY(0.25));
        snd(p.getLocation(), "entity.player.attack.sweep", 1f);
        new BukkitRunnable() {
            int t = 0;
            final Set<UUID> hit = new HashSet<>();

            @Override
            public void run() {
                if (++t > 8 || !p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 5, 0.2, 0.2, 0.2, 0.01);
                for (LivingEntity e : near(p, p.getLocation(), 2.2)) {
                    if (!hit.add(e.getUniqueId())) continue;
                    double d = dmg;
                    if (back && e.getLocation().getDirection().dot(p.getLocation().getDirection()) < 0.3) d = dmg / 2;
                    e.damage(d, p);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return true;
    }

    private boolean projectile(Player p, Ability a) {
        double dmg = a.d("degats", 6);
        double range = a.d("portee", 30);
        int bounces = a.i("rebonds", 0);
        Location eye = p.getEyeLocation();
        RayTraceResult rr = p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, 0.5,
                en -> isTarget(p, en));
        Location end = rr != null ? rr.getHitPosition().toLocation(p.getWorld()) : eye.clone().add(eye.getDirection().multiply(range));
        line(eye, end, Particle.CRIT);
        snd(p.getLocation(), "entity.arrow.shoot", 1.2f);
        if (rr != null && rr.getHitEntity() instanceof LivingEntity first) {
            Set<UUID> done = new HashSet<>();
            LivingEntity cur = first;
            done.add(cur.getUniqueId());
            cur.damage(dmg, p);
            for (int i = 0; i < bounces; i++) {
                LivingEntity next = null;
                double best = 64;
                for (LivingEntity e : near(p, cur.getLocation(), 8)) {
                    if (done.contains(e.getUniqueId())) continue;
                    double d = e.getLocation().distanceSquared(cur.getLocation());
                    if (d < best) {
                        best = d;
                        next = e;
                    }
                }
                if (next == null) break;
                line(cur.getEyeLocation(), next.getEyeLocation(), Particle.CRIT);
                next.damage(dmg, p);
                done.add(next.getUniqueId());
                cur = next;
            }
        }
        return true;
    }

    private boolean aoeBlast(Player p, Ability a) {
        double r = a.d("rayon", 4), dmg = a.d("degats", 6);
        Location c = p.getLocation();
        c.getWorld().spawnParticle(Particle.EXPLOSION, c, 3, r / 3, 0.3, r / 3, 0);
        snd(c, "entity.generic.explode", 1f);
        for (LivingEntity e : near(p, c, r)) {
            e.damage(dmg, p);
            Vector kb = e.getLocation().toVector().subtract(c.toVector()).setY(0);
            if (kb.lengthSquared() > 0.01) kb = kb.normalize().multiply(0.8);
            e.setVelocity(kb.setY(0.4));
        }
        return true;
    }

    private boolean heal(Player p, double amount) {
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double max = mh != null ? mh.getValue() : 20;
        p.setHealth(Math.min(max, p.getHealth() + amount));
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 15, 0.4, 0.5, 0.4, 0);
        snd(p.getLocation(), "entity.player.levelup", 1.5f);
        return true;
    }

    private boolean shield(Player p, Ability a) {
        p.setAbsorptionAmount(a.d("absorption", 8));
        p.getWorld().spawnParticle(Particle.ENCHANT, p.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0.5);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) p.setAbsorptionAmount(0);
        }, a.i("duree", 6) * 20L);
        return true;
    }

    private boolean invisibility(Player p, Ability a) {
        effect(p, "INVISIBILITY", a.i("duree", 5) * 20, 0);
        p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation().add(0, 1, 0), 25, 0.3, 0.6, 0.3, 0.02);
        return true;
    }

    public void breakInvisibility(Player p) {
        PotionEffectType t = type("INVISIBILITY");
        if (t != null && p.hasPotionEffect(t)) p.removePotionEffect(t);
    }

    private boolean teleport(Player p, Ability a) {
        double range = a.d("portee", 10);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult rr = p.getWorld().rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        Vector end = rr != null
                ? rr.getHitPosition().subtract(dir.clone().multiply(0.6))
                : eye.toVector().add(dir.clone().multiply(range));
        Location from = p.getLocation();
        Location dest = end.toLocation(p.getWorld(), from.getYaw(), from.getPitch()).subtract(0, 1.62, 0);
        for (int i = 0; i < 3 && dest.getBlock().getType().isSolid(); i++) dest.add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.5);
        p.teleport(dest);
        p.getWorld().spawnParticle(Particle.PORTAL, dest.clone().add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.5);
        snd(dest, "entity.enderman.teleport", 1f);
        p.setFallDistance(0);
        return true;
    }

    private boolean buff(Player p, Ability a) {
        int ticks = a.i("duree", 6) * 20;
        for (String spec : a.list("effets")) effectSpec(p, spec, ticks);
        p.getWorld().spawnParticle(Particle.CRIT, p.getLocation().add(0, 1, 0), 25, 0.4, 0.7, 0.4, 0.2);
        snd(p.getLocation(), "entity.player.levelup", 0.8f);
        return true;
    }

    private boolean leap(Player p, Ability a) {
        Vector v = flatDir(p).multiply(0.7);
        v.setY(a.d("hauteur", 1.2));
        p.setVelocity(v);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.02);
        return true;
    }

    private boolean trap(Player p, Ability a) {
        traps.add(new Trap(p.getUniqueId(), p.getLocation().clone(), a.d("degats", 8),
                System.currentTimeMillis() + a.i("duree", 30) * 1000L));
        p.sendMessage(Msg.c("<gray>Piège posé."));
        return true;
    }

    private void tickTraps() {
        long now = System.currentTimeMillis();
        Iterator<Trap> it = traps.iterator();
        while (it.hasNext()) {
            Trap t = it.next();
            Player owner = Bukkit.getPlayer(t.owner());
            if (owner == null || t.expires() < now || t.loc().getWorld() == null) {
                it.remove();
                continue;
            }
            t.loc().getWorld().spawnParticle(Particle.SMOKE, t.loc().clone().add(0, 0.1, 0), 1, 0.2, 0, 0.2, 0);
            for (LivingEntity e : near(owner, t.loc(), 1.5)) {
                e.damage(t.dmg(), owner);
                t.loc().getWorld().spawnParticle(Particle.EXPLOSION, t.loc(), 1);
                snd(t.loc(), "entity.generic.explode", 1.3f);
                it.remove();
                break;
            }
        }
    }

    private boolean pull(Player p, Ability a) {
        LivingEntity t = targetEntity(p, a.d("portee", 12));
        if (t == null) {
            p.sendActionBar(Msg.c("<red>Aucune cible."));
            return false;
        }
        Vector v = p.getLocation().toVector().subtract(t.getLocation().toVector());
        if (v.lengthSquared() > 1) t.setVelocity(v.normalize().multiply(1.4).setY(0.3));
        line(p.getEyeLocation(), t.getEyeLocation(), Particle.CRIT);
        return true;
    }

    private boolean lightning(Player p, Ability a) {
        double dmg = a.d("degats", 8);
        LivingEntity t = targetEntity(p, 30);
        Location loc;
        if (t != null) {
            loc = t.getLocation();
        } else {
            Location eye = p.getEyeLocation();
            RayTraceResult rr = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), 30, FluidCollisionMode.NEVER, true);
            loc = rr != null ? rr.getHitPosition().toLocation(p.getWorld()) : eye.clone().add(eye.getDirection().multiply(15));
        }
        loc.getWorld().strikeLightningEffect(loc);
        for (LivingEntity e : near(p, loc, 3)) e.damage(dmg, p);
        return true;
    }

    private boolean fireWave(Player p, Ability a) {
        double r = a.d("rayon", 5), dmg = a.d("degats", 6);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        for (double i = 1; i <= r; i += 1) {
            p.getWorld().spawnParticle(Particle.FLAME, eye.clone().add(dir.clone().multiply(i)), 8, 0.4, 0.4, 0.4, 0.02);
        }
        snd(p.getLocation(), "entity.blaze.shoot", 1f);
        for (LivingEntity e : near(p, p.getLocation(), r)) {
            Vector to = e.getLocation().toVector().subtract(p.getLocation().toVector());
            if (to.lengthSquared() < 0.01 || dir.angle(to) < 1.0f) {
                e.damage(dmg, p);
                e.setFireTicks(80);
            }
        }
        return true;
    }

    private boolean freeze(Player p, Ability a) {
        LivingEntity t = targetEntity(p, a.d("portee", 10));
        if (t == null) {
            p.sendActionBar(Msg.c("<red>Aucune cible."));
            return false;
        }
        int ticks = a.i("duree", 3) * 20;
        effect(t, "SLOWNESS", ticks, 6);
        effect(t, "JUMP_BOOST", ticks, 128);
        t.setFreezeTicks(ticks + 100);
        t.getWorld().spawnParticle(Particle.SNOWFLAKE, t.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.02);
        snd(t.getLocation(), "block.glass.break", 1f);
        return true;
    }

    private void track(Player owner, Entity e, int seconds) {
        e.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        summons.computeIfAbsent(owner.getUniqueId(), k -> new ArrayList<>()).add(e);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (e.isValid()) e.remove();
        }, seconds * 20L);
    }

    private boolean clones(Player p, Ability a) {
        int n = a.i("nombre", 3), sec = a.i("duree", 5);
        for (int i = 0; i < n; i++) {
            Location l = p.getLocation().add(rnd.nextDouble() * 4 - 2, 0, rnd.nextDouble() * 4 - 2);
            Zombie z = p.getWorld().spawn(l, Zombie.class, zz -> {
                zz.setBaby(false);
                zz.setShouldBurnInDay(false);
                zz.customName(Msg.c("<yellow>Clone de " + p.getName()));
                zz.setCustomNameVisible(true);
                zz.setRemoveWhenFarAway(true);
            });
            track(p, z, sec);
            p.getWorld().spawnParticle(Particle.CLOUD, l, 10, 0.3, 0.5, 0.3, 0.02);
        }
        snd(p.getLocation(), "entity.illusioner.cast_spell", 1f);
        return true;
    }

    private boolean summon(Player p, Ability a) {
        EntityType et;
        try {
            et = EntityType.valueOf(a.s("entite", "WOLF").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            et = EntityType.WOLF;
        }
        int n = a.i("nombre", 2), sec = a.i("duree", 15);
        for (int i = 0; i < n; i++) {
            Location l = p.getLocation().add(rnd.nextDouble() * 3 - 1.5, 0, rnd.nextDouble() * 3 - 1.5);
            Entity e = p.getWorld().spawnEntity(l, et);
            if (e instanceof Tameable t) {
                t.setOwner(p);
                t.setTamed(true);
            }
            track(p, e, sec);
        }
        snd(p.getLocation(), "entity.wolf.howl", 1f);
        return true;
    }

    private boolean zone(Player p, Ability a, String effectName, int amp, Particle particle) {
        double r = a.d("rayon", 4);
        int sec = a.i("duree", 5);
        Location c = p.getLocation().clone();
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (t++ >= sec * 2 || !p.isOnline()) {
                    cancel();
                    return;
                }
                c.getWorld().spawnParticle(particle, c.clone().add(0, 0.5, 0), 40, r / 2, 0.5, r / 2, 0.01);
                for (LivingEntity e : near(p, c, r)) effect(e, effectName, 60, amp);
            }
        }.runTaskTimer(plugin, 0L, 10L);
        return true;
    }

    private boolean lifesteal(Player p, Ability a) {
        LivingEntity t = targetEntity(p, a.d("portee", 8));
        if (t == null) {
            p.sendActionBar(Msg.c("<red>Aucune cible."));
            return false;
        }
        t.damage(a.d("degats", 6), p);
        line(t.getEyeLocation(), p.getEyeLocation(), Particle.CRIT);
        return heal(p, a.d("soin", 6));
    }

    private boolean push(Player p, Ability a) {
        double force = a.d("force", 2.0);
        Location c = p.getLocation();
        c.getWorld().spawnParticle(Particle.CLOUD, c.clone().add(0, 1, 0), 30, 1, 0.5, 1, 0.1);
        snd(c, "entity.generic.explode", 1.5f);
        for (LivingEntity e : near(p, c, a.d("rayon", 5))) {
            Vector v = e.getLocation().toVector().subtract(c.toVector()).setY(0);
            if (v.lengthSquared() < 0.01) v = new Vector(0, 0, 1);
            e.setVelocity(v.normalize().multiply(force).setY(0.4));
        }
        return true;
    }

    private boolean counter(Player p, Ability a) {
        counters.put(p.getUniqueId(), new double[]{System.currentTimeMillis() + a.d("fenetre", 1.5) * 1000, a.d("degats_renvoyes", 8)});
        p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, p.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0.1);
        return true;
    }

    /** Appelé quand le joueur est touché : renvoie les dégâts à rendre, ou -1 si pas de parade active. */
    public double consumeCounter(Player p) {
        double[] c = counters.get(p.getUniqueId());
        if (c == null) return -1;
        counters.remove(p.getUniqueId());
        if (c[0] < System.currentTimeMillis()) return -1;
        snd(p.getLocation(), "item.shield.block", 1f);
        return c[1];
    }

    private boolean multishot(Player p, Ability a) {
        int n = a.i("fleches", 5);
        Vector base = p.getEyeLocation().getDirection();
        for (int i = 0; i < n; i++) {
            double angle = (i - (n - 1) / 2.0) * Math.toRadians(8);
            Arrow ar = p.launchProjectile(Arrow.class, base.clone().rotateAroundY(angle).multiply(2.5));
            ar.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            Bukkit.getScheduler().runTaskLater(plugin, ar::remove, 60L);
        }
        snd(p.getLocation(), "entity.arrow.shoot", 0.8f);
        return true;
    }

    private boolean flight(Player p, Ability a) {
        p.setAllowFlight(true);
        p.setFlying(true);
        p.setVelocity(new Vector(0, 0.8, 0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> stopFlight(p), a.i("duree", 3) * 20L);
        return true;
    }

    private void stopFlight(Player p) {
        if (!p.isOnline()) return;
        GameMode gm = p.getGameMode();
        if (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
        p.setFallDistance(0);
        effect(p, "SLOW_FALLING", 60, 0);
    }

    private boolean randomEffect(Player p, Ability a) {
        List<String> pool = a.list("effets_possibles");
        if (pool.isEmpty()) return false;
        String pick = pool.get(rnd.nextInt(pool.size())).toUpperCase(Locale.ROOT);
        p.sendMessage(Msg.c("<light_purple>Surprise : <white>" + pick));
        switch (pick) {
            case "HEAL" -> heal(p, 6);
            case "SPEED" -> effect(p, "SPEED", 120, 2);
            case "STRENGTH" -> effect(p, "STRENGTH", 120, 1);
            case "WEAKNESS_ENNEMIS" -> {
                for (LivingEntity e : near(p, p.getLocation(), 6)) {
                    effect(e, "WEAKNESS", 100, 1);
                    effect(e, "SLOWNESS", 100, 1);
                }
            }
            case "EXPLOSION" -> {
                p.getWorld().spawnParticle(Particle.EXPLOSION, p.getLocation(), 2, 1, 0.3, 1, 0);
                snd(p.getLocation(), "entity.generic.explode", 1f);
                for (LivingEntity e : near(p, p.getLocation(), 4)) e.damage(5, p);
            }
            default -> {
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ nettoyage

    public void resetCooldowns(Player p) {
        cooldowns.remove(p.getUniqueId());
        p.setCooldown(FFAManager.A1, 0);
        p.setCooldown(FFAManager.A2, 0);
    }

    /** À appeler à la mort, à la déconnexion ou au changement de kit. */
    public void cleanup(Player p) {
        resetCooldowns(p);
        counters.remove(p.getUniqueId());
        traps.removeIf(t -> t.owner().equals(p.getUniqueId()));
        List<Entity> list = summons.remove(p.getUniqueId());
        if (list != null) for (Entity e : list) if (e.isValid()) e.remove();
        stopFlight(p);
    }

    public void shutdown() {
        for (List<Entity> list : summons.values()) for (Entity e : list) if (e.isValid()) e.remove();
        summons.clear();
        traps.clear();
    }
}

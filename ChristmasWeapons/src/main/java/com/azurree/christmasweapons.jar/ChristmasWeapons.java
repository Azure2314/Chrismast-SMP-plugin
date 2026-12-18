
package com.azurree.christmasweapons;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import java.util.*;

public final class ChristmasWeapons extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey weaponKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> stunned = new HashMap<>();
    private final Map<UUID, String> recipeEditors = new HashMap<>();
    private final int[] recipeSlots = {10,11,12,19,20,21,28,29,30};

    private record Weapon(String id, String name, Material material, ChatColor color, String ability1, String ability2) {}

    private final List<Weapon> weapons = List.of(
        new Weapon("frostmourne", "Frostmourne", Material.NETHERITE_SWORD, ChatColor.AQUA, "Frost Slash", "Frozen Prison"),
        new Weapon("emberfang", "Emberfang", Material.DIAMOND_SWORD, ChatColor.RED, "Flame Burst", "Burning Dash"),
        new Weapon("hollybreaker", "Hollybreaker", Material.NETHERITE_AXE, ChatColor.GREEN, "Heavy Chop", "Winterquake"),
        new Weapon("starfall", "Starfall", Material.BOW, ChatColor.GOLD, "Frost Arrow", "Star Shower"),
        new Weapon("glacier_wrath", "Glacier's Wrath", Material.TRIDENT, ChatColor.BLUE, "Ice Spear", "Tidal Freeze"),
        new Weapon("noels_judgment", "Noel's Judgment", Material.MACE, ChatColor.YELLOW, "Divine Impact", "Sacred Guard"),
        new Weapon("silent_night", "Silent Night", Material.DIAMOND_SWORD, ChatColor.DARK_PURPLE, "Shadowstep", "Vanishing Act"),
        new Weapon("evergreen", "Evergreen", Material.BLAZE_ROD, ChatColor.DARK_GREEN, "Healing Snow", "Snowstorm")
    );

    @Override
    public void onEnable() {
        saveDefaultConfig();
        weaponKey = new NamespacedKey(this, "christmas_weapon");
        Bukkit.getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("xmasweapons")).setExecutor(this);
        Objects.requireNonNull(getCommand("editrecipe")).setExecutor(this);
        registerSavedRecipes();
        getLogger().info("ChristmasWeapons enabled. Press F / Shift+F with a weapon.");
    }

    private Weapon findWeapon(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
        if (id == null) return null;
        return weapons.stream().filter(w -> w.id().equals(id)).findFirst().orElse(null);
    }

    private ItemStack makeWeapon(Weapon w) {
        ItemStack item = new ItemStack(w.material());
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(w.color() + "§l" + w.name());
        meta.setCustomModelData(modelData(w.id()));
        meta.setLore(List.of("§7Christmas Relic", "", "§fF: §b" + w.ability1(), "§fShift + F: §b" + w.ability2(), "", "§8Two abilities • Balanced PvP"));
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, w.id());
        meta.setUnbreakable(true);
        item.setItemMeta(meta);
        return item;
    }

    private int modelData(String id) {
        return switch (id) {
            case "frostmourne" -> 101;
            case "emberfang" -> 102;
            case "hollybreaker" -> 103;
            case "starfall" -> 104;
            case "glacier_wrath" -> 105;
            case "noels_judgment" -> 106;
            case "silent_night" -> 107;
            default -> 108;
        };
    }

    private NamespacedKey recipeKey(String id) {
        return new NamespacedKey(this, "crafted_" + id);
    }

    private void registerSavedRecipes() {
        for (Weapon w : weapons) {
            List<String> entries = getConfig().getStringList("recipes." + w.id());
            if (entries.isEmpty()) continue;

            ShapelessRecipe recipe = new ShapelessRecipe(recipeKey(w.id()), makeWeapon(w));
            boolean valid = true;

            for (String entry : entries) {
                try {
                    String[] bits = entry.split(":");
                    Material m = Material.valueOf(bits[0]);
                    int amount = bits.length > 1 ? Integer.parseInt(bits[1]) : 1;
                    if (!m.isItem() || amount < 1 || amount > 64) {
                        valid = false;
                        break;
                    }
                    recipe.addIngredient(m);
                } catch (Exception ex) {
                    valid = false;
                    break;
                }
            }

            if (valid) {
                Bukkit.removeRecipe(recipeKey(w.id()));
                Bukkit.addRecipe(recipe);
            }
        }
    }

    private void openRecipeEditor(Player player, Weapon weapon) {
        Inventory inv = Bukkit.createInventory(null, 45, "Edit Recipe: " + weapon.id());
        ItemStack save = new ItemStack(Material.EMERALD_BLOCK);
        ItemMeta meta = save.getItemMeta();
        meta.setDisplayName("§a§lSAVE RECIPE");
        meta.setLore(List.of("§7Place ingredients in the 3x3 grid", "§7Then click here to save."));
        save.setItemMeta(meta);
        inv.setItem(40, save);
        player.openInventory(inv);
        recipeEditors.put(player.getUniqueId(), weapon.id());
    }

    @EventHandler
    public void onRecipeEditorClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String id = recipeEditors.get(player.getUniqueId());
        if (id == null || !event.getView().getTitle().equals("Edit Recipe: " + id)) return;

        int raw = event.getRawSlot();

        if (raw == 40) {
            event.setCancelled(true);
            List<String> ingredients = new ArrayList<>();
            Inventory top = event.getView().getTopInventory();

            for (int slot : recipeSlots) {
                ItemStack item = top.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    ingredients.add(item.getType().name());
                }
            }

            if (ingredients.isEmpty()) {
                player.sendMessage("§cAdd at least one ingredient first.");
                return;
            }

            getConfig().set("recipes." + id, ingredients);
            saveConfig();
            Bukkit.removeRecipe(recipeKey(id));

            Weapon w = weapons.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);

            if (w != null) {
                ShapelessRecipe recipe = new ShapelessRecipe(recipeKey(id), makeWeapon(w));
                for (String entry : ingredients) {
                    String[] bits = entry.split(":");
                    recipe.addIngredient(Material.valueOf(bits[0]));
                }
                Bukkit.addRecipe(recipe);
            }

            recipeEditors.remove(player.getUniqueId());
            player.closeInventory();
            player.sendMessage("§aRecipe saved for §f" + id + "§a!");
            return;
        }

        if (raw >= 0 && raw < event.getView().getTopInventory().getSize()) {
            if (Arrays.stream(recipeSlots).noneMatch(slot -> slot == raw)) {
                event.setCancelled(true);
            }
        } else if (event.isShiftClick()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onRecipeEditorClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        recipeEditors.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        Player p = event.getPlayer();
        Weapon w = findWeapon(p.getInventory().getItemInMainHand());

        if (w == null) w = findWeapon(p.getInventory().getItemInOffHand());
        if (w == null) return;

        event.setCancelled(true);

        boolean second = p.isSneaking();
        String ability = w.id() + ":" + (second ? "2" : "1");
        long now = System.currentTimeMillis();

        long until = cooldowns.getOrDefault(p.getUniqueId() + ":" + ability, 0L);
        if (until > now) {
            tell(p, "§cAbility cooldown: §f" + String.format(Locale.US, "%.1f", (until - now) / 1000.0) + "s");
            return;
        }

        int seconds = getConfig().getInt("cooldowns." + w.id() + "." + (second ? "ability2" : "ability1"), defaultCooldown(w.id(), second));
        cooldowns.put(p.getUniqueId() + ":" + ability, now + seconds * 1000L);
        activate(p, w, second);
    }

    private int defaultCooldown(String id, boolean second) {
        int[] values = switch (id) {
            case "frostmourne" -> new int[]{12,35};
            case "emberfang" -> new int[]{12,30};
            case "hollybreaker" -> new int[]{10,28};
            case "starfall" -> new int[]{8,25};
            case "glacier_wrath" -> new int[]{10,30};
            case "noels_judgment" -> new int[]{12,35};
            case "silent_night" -> new int[]{10,35};
            default -> new int[]{15,40};
        };
        return values[second ? 1 : 0];
    }

    private void activate(Player p, Weapon w, boolean second) {
        switch (w.id()) {
            case "frostmourne" -> { if (second) frozenPrison(p); else frostSlash(p); }
            case "emberfang" -> { if (second) burningDash(p); else flameBurst(p); }
            case "hollybreaker" -> { if (second) winterquake(p); else heavyChop(p); }
            case "starfall" -> { if (second) starShower(p); else frostArrow(p); }
            case "glacier_wrath" -> { if (second) tidalFreeze(p); else iceSpear(p); }
            case "noels_judgment" -> { if (second) sacredGuard(p); else divineImpact(p); }
            case "silent_night" -> { if (second) vanish(p); else shadowstep(p); }
            case "evergreen" -> { if (second) snowstorm(p); else healingSnow(p); }
        }
    }

    private void frostSlash(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1, .6f);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();

        for (int i = 1; i <= 7; i++) {
            Location at = eye.clone().add(dir.clone().multiply(i));
            p.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 12, .35, .35, .35, .01);
            for (Entity e : at.getWorld().getNearbyEntities(at, .8, .8, .8)) {
                if (e instanceof LivingEntity le && validTarget(p, le)) {
                    le.damage(4, p);
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
                }
            }
        }
        tell(p, "§bFrost Slash!");
    }

    private void frozenPrison(Player p) {
        LivingEntity target = target(p, 9, 1.4);
        if (target == null) {
            tell(p, "§7No target in range.");
            return;
        }

        stunned.put(target.getUniqueId(), System.currentTimeMillis() + 2500);
        target.setFreezeTicks(Math.max(target.getFreezeTicks(), 140));
        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 10, true, true, true));
        target.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 50, 128, true, false, false));
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_GLASS_BREAK, 1, .5f);
        target.getWorld().spawnParticle(Particle.SNOWFLAKE, target.getLocation().add(0, 1, 0), 45, .7, 1, .7, .03);

        tell(p, "§bFrozen Prison hit " + target.getName() + "!");
        if (target instanceof Player victim) tell(victim, "§bYou are frozen for 2.5 seconds!");

        Bukkit.getScheduler().runTaskLater(this, () -> stunned.remove(target.getUniqueId()), 50L);
    }

    @EventHandler
    public void onStunnedMove(PlayerMoveEvent e) {
        Long until = stunned.get(e.getPlayer().getUniqueId());
        if (until != null && until > System.currentTimeMillis() && e.getTo() != null &&
            (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getY() != e.getTo().getY() || e.getFrom().getZ() != e.getTo().getZ())) {
            Location to = e.getFrom().clone();
            to.setYaw(e.getTo().getYaw());
            to.setPitch(e.getTo().getPitch());
            e.setTo(to);
        }
    }

    private void flameBurst(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1, 1);
        p.getWorld().spawnParticle(Particle.FLAME, p.getLocation(), 55, 2, 1, 2, .04);
        for (Entity e : p.getNearbyEntities(3, 2, 3)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                le.damage(3, p);
                le.setFireTicks(30);
            }
        }
        tell(p, "§cFlame Burst!");
    }

    private void burningDash(Player p) {
        Vector v = p.getLocation().getDirection().normalize().multiply(1.25);
        v.setY(Math.max(.15, v.getY()));
        p.setVelocity(v);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1, 1.3f);
        p.getWorld().spawnParticle(Particle.FLAME, p.getLocation(), 25, .5, .3, .5, .03);
    }

    private void heavyChop(Player p) {
        LivingEntity t = target(p, 4, 1.5);
        if (t == null) {
            tell(p, "§7No target in range.");
            return;
        }
        t.damage(5, p);
        t.setVelocity(p.getLocation().getDirection().multiply(.65).setY(.25));
        p.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, 1, 0), 18, .3, .4, .3, .1);
    }

    private void winterquake(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, .7f, .8f);
        p.getWorld().spawnParticle(Particle.SNOWFLAKE, p.getLocation(), 70, 3, .4, 3, .04);
        for (Entity e : p.getNearbyEntities(4, 2, 4)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                le.damage(3, p);
                Vector kb = le.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(.75);
                kb.setY(.25);
                le.setVelocity(kb);
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 30, 0));
            }
        }
    }

    private void frostArrow(Player p) {
        Arrow a = p.launchProjectile(Arrow.class);
        a.setVelocity(p.getLocation().getDirection().multiply(2.4));
        a.setCustomName("xmas_frost_arrow");
        a.setGlowing(true);
        a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
    }

    @EventHandler
    public void onArrow(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Arrow a && "xmas_frost_arrow".equals(a.getCustomName()) && e.getEntity() instanceof LivingEntity le) {
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1));
            le.getWorld().spawnParticle(Particle.SNOWFLAKE, le.getLocation().add(0, 1, 0), 20, .4, .5, .4, .02);
        }
    }

    private void starShower(Player p) {
        for (int i = -2; i <= 2; i++) {
            Arrow a = p.launchProjectile(Arrow.class);
            Vector d = p.getLocation().getDirection().clone().rotateAroundY(Math.toRadians(i * 7));
            a.setVelocity(d.multiply(2.1));
            a.setDamage(3);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1, 1.4f);
    }

    private void iceSpear(Player p) {
        Snowball b = p.launchProjectile(Snowball.class);
        b.setVelocity(p.getLocation().getDirection().multiply(2.2));
        b.setCustomName("xmas_ice_spear");
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 1, 1.4f);
    }

    @EventHandler
    public void onSpearHit(org.bukkit.event.entity.ProjectileHitEvent e) {
        if (e.getEntity() instanceof Snowball b && "xmas_ice_spear".equals(b.getCustomName()) &&
            e.getHitEntity() instanceof LivingEntity le && b.getShooter() instanceof Player p) {
            le.damage(4, p);
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 50, 1));
            le.getWorld().spawnParticle(Particle.SNOWFLAKE, le.getLocation(), 30, .5, .5, .5, .03);
        }
    }

    private void tidalFreeze(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_DROWNED_SHOOT, 1, .7f);
        p.getWorld().spawnParticle(Particle.SPLASH, p.getLocation(), 65, 3, .5, 3, .1);
        for (Entity e : p.getNearbyEntities(4, 2, 4)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                le.damage(2, p);
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2));
            }
        }
    }

    private void divineImpact(Player p) {
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, .8f, .8f);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 35, 2, .3, 2, .03);
        for (Entity e : p.getNearbyEntities(3, 2, 3)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                le.damage(4, p);
                le.setVelocity(le.getLocation().toVector().subtract(p.getLocation().toVector()).normalize().multiply(.5).setY(.35));
            }
        }
    }

    private void sacredGuard(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 0));
        p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 60, 0));
        p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 35, .8, .8, .8, .05);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1, 1.3f);
    }

    private void shadowstep(Player p) {
        Location dest = p.getLocation().clone();
        Vector d = dest.getDirection().normalize();
        for (int i = 0; i < 5; i++) {
            Location check = dest.clone().add(d.clone().multiply(i + 1));
            if (!check.getBlock().isPassable() || !check.clone().add(0, 1, 0).getBlock().isPassable()) break;
            dest = check;
        }
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
        p.getWorld().spawnParticle(Particle.PORTAL, p.getLocation(), 35, .5, 1, .5, .2);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1, 1.3f);
    }

    private void vanish(Player p) {
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 40, 0, false, false, true));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, 0));
        p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation(), 30, .5, 1, .5, .03);
    }

    private void healingSnow(Player p) {
        double healed = Math.min(4, p.getMaxHealth() - p.getHealth());
        p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + 4));
        p.getWorld().spawnParticle(Particle.SNOWFLAKE, p.getLocation().add(0, 1, 0), 45, .8, 1, .8, .04);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.5f);
        tell(p, "§aHealing Snow: +" + (int) healed + " health.");
    }

    private void snowstorm(Player p) {
        p.getWorld().spawnParticle(Particle.SNOWFLAKE, p.getLocation(), 100, 4, 1, 4, .04);
        p.getWorld().playSound(p.getLocation(), Sound.WEATHER_RAIN_ABOVE, 1, .6f);
        for (Entity e : p.getNearbyEntities(5, 2, 5)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
            }
        }
    }

    private boolean validTarget(Player p, LivingEntity e) {
        return e != p && !e.isDead() && (!(e instanceof Player other) || !other.getGameMode().equals(GameMode.SPECTATOR));
    }

    private LivingEntity target(Player p, double range, double dotMin) {
        LivingEntity best = null;
        double bestDist = range + 1;
        Vector dir = p.getEyeLocation().getDirection().normalize();

        for (Entity e : p.getNearbyEntities(range, range, range)) {
            if (e instanceof LivingEntity le && validTarget(p, le)) {
                Vector to = le.getEyeLocation().toVector().subtract(p.getEyeLocation().toVector());
                double dist = to.length();
                if (dist <= range && dir.dot(to.normalize()) > dotMin / range && dist < bestDist && p.hasLineOfSight(le)) {
                    best = le;
                    bestDist = dist;
                }
            }
        }
        return best;
    }

    private void tell(Player p, String msg) {
        if (getConfig().getBoolean("settings.ability_messages", true)) {
            p.sendActionBar(net.kyori.adventure.text.Component.text(ChatColor.stripColor(msg)));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("editrecipe")) {
            if (!(sender instanceof Player player) || !player.isOp()) {
                sender.sendMessage("§cOnly server operators can use /editrecipe.");
                return true;
            }
            if (args.length != 1) {
                player.sendMessage("§cUsage: /editrecipe <weapon>");
                return true;
            }
            Weapon w = weapons.stream().filter(x -> x.id().equalsIgnoreCase(args[0])).findFirst().orElse(null);
            if (w == null) {
                player.sendMessage("§cUnknown weapon. Use /xw list.");
                return true;
            }
            openRecipeEditor(player, w);
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§b/xw give <player> <weapon> | /xw list | /xw reload");
            return true;
        }

        if (args[0].equalsIgnoreCase("list")) {
            sender.sendMessage("§bChristmas weapons: §f" + String.join(", ", weapons.stream().map(Weapon::id).toList()));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("christmasweapons.admin")) {
                sender.sendMessage("§cNo permission.");
                return true;
            }
            reloadConfig();
            sender.sendMessage("§aChristmasWeapons config reloaded.");
            return true;
        }

        if (args[0].equalsIgnoreCase("give")) {
            if (!sender.hasPermission("christmasweapons.admin")) {
                sender.sendMessage("§cNo permission.");
                return true;
            }
            if (args.length < 3) {
                sender.sendMessage("§cUsage: /xw give <player> <weapon>");
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[1]);
            Weapon w = weapons.stream().filter(x -> x.id().equalsIgnoreCase(args[2])).findFirst().orElse(null);

            if (target == null || w == null) {
                sender.sendMessage("§cPlayer not online or weapon ID invalid. Use /xw list.");
                return true;
            }

            Map<Integer, ItemStack> leftover = target.getInventory().addItem(makeWeapon(w));
            leftover.values().forEach(item -> target.getWorld().dropItemNaturally(target.getLocation(), item));
            sender.sendMessage("§aGave " + w.name() + " to " + target.getName() + ".");
            return true;
        }

        return true;
    }
}

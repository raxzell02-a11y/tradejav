package id.my.javrock.fish.trade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TradeConfigManager {

    public static final long MIN_BLAST_DURATION_MILLIS = 4L * 24L * 60L * 60L * 1000L; // Minimal 4 hari
    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private static final DateTimeFormatter EXPIRE_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final JavrockTradeAddon plugin;
    private final NamespacedKey blastKey;
    private final NamespacedKey blastExpireKey;
    private final NamespacedKey rareFishKey;

    private final Map<String, UltraRareFishSpec> ultraRareFishMap = new HashMap<>();

    public record UltraRareFishSpec(
            String key,
            String displayNameMini,
            String plainNameLower,
            Material material,
            double weight,
            int minRodTier,
            int playerPoints,
            List<String> loreLines
    ) {}

    public TradeConfigManager(JavrockTradeAddon plugin) {
        this.plugin = plugin;
        Plugin jf = getJavrockFishOrSelf();
        this.blastKey = new NamespacedKey(jf, "blast_3x3_pickaxe");
        this.blastExpireKey = new NamespacedKey(jf, "blast_3x3_expires_at");
        this.rareFishKey = new NamespacedKey(jf, "ultra_rare_fish_key");
        reload();
    }

    private Plugin getJavrockFishOrSelf() {
        Plugin jf = Bukkit.getPluginManager().getPlugin("JavrockFish");
        return jf != null ? jf : plugin;
    }

    public NamespacedKey getBlastKey() {
        return blastKey;
    }

    public NamespacedKey getBlastExpireKey() {
        return blastExpireKey;
    }

    public NamespacedKey getRareFishKey() {
        return rareFishKey;
    }

    public long getBlastDurationMillis() {
        long configuredSec = plugin.getConfig().getLong("blast-pickaxe.duration-seconds", 345600L);
        long configuredMillis = configuredSec * 1000L;
        return Math.max(MIN_BLAST_DURATION_MILLIS, configuredMillis);
    }

    public long getTradeCooldownMillis() {
        long sec = Math.max(0L, plugin.getConfig().getLong("blast-pickaxe.trade-cooldown-seconds", 345600L));
        return sec * 1000L;
    }

    public void reload() {
        ultraRareFishMap.clear();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("ultra-rare-fish");
        if (section == null) {
            return;
        }

        for (String key : section.getKeys(false)) {
            ConfigurationSection fishSec = section.getConfigurationSection(key);
            if (fishSec == null) {
                continue;
            }
            Material mat = parseMaterial(fishSec.getString("material", "TROPICAL_FISH"), Material.TROPICAL_FISH);
            String nameMini = fishSec.getString("name", key);
            String plainLower = PlainTextComponentSerializer.plainText()
                    .serialize(MINI_MESSAGE.deserialize(nameMini))
                    .toLowerCase();
            double weight = fishSec.getDouble("weight", 0.25);
            int minTier = fishSec.getInt("min-rod-tier", 4);
            int points = fishSec.getInt("player-points", 0);
            List<String> lore = fishSec.getStringList("lore");

            ultraRareFishMap.put(key.toLowerCase(), new UltraRareFishSpec(
                    key.toLowerCase(), nameMini, plainLower, mat, weight, minTier, points, lore
            ));
        }
    }

    public Map<String, UltraRareFishSpec> getUltraRareFishMap() {
        return ultraRareFishMap;
    }

    public UltraRareFishSpec getUltraRareFish(String key) {
        if (key == null) return null;
        return ultraRareFishMap.get(key.toLowerCase());
    }

    public UltraRareFishSpec matchUltraRareFish(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0) {
            return null;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            String taggedKey = meta.getPersistentDataContainer().get(rareFishKey, PersistentDataType.STRING);
            if (taggedKey != null && ultraRareFishMap.containsKey(taggedKey.toLowerCase())) {
                return ultraRareFishMap.get(taggedKey.toLowerCase());
            }
            if (meta.hasDisplayName()) {
                String plain = PlainTextComponentSerializer.plainText().serialize(meta.displayName()).toLowerCase();
                for (UltraRareFishSpec spec : ultraRareFishMap.values()) {
                    if (!spec.plainNameLower().isEmpty() && plain.contains(spec.plainNameLower())) {
                        return spec;
                    }
                }
            }
        }
        return null;
    }

    public ItemStack createUltraRareFishItem(String key, int amount) {
        UltraRareFishSpec spec = getUltraRareFish(key);
        if (spec == null) {
            return null;
        }
        ItemStack item = new ItemStack(spec.material(), Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MINI_MESSAGE.deserialize(spec.displayNameMini()));
            List<Component> lore = new ArrayList<>();
            for (String line : spec.loreLines()) {
                lore.add(MINI_MESSAGE.deserialize(line));
            }
            meta.lore(lore);
            meta.getPersistentDataContainer().set(rareFishKey, PersistentDataType.STRING, spec.key());
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createMutiaraItem(int amount) {
        FileConfiguration cfg = getSourceConfig();
        Material mat = parseMaterial(cfg.getString("upgrade-item.material", "HEART_OF_THE_SEA"), Material.HEART_OF_THE_SEA);
        String name = cfg.getString("upgrade-item.name", "ᴍᴜᴛɪᴀʀᴀ ᴀʀᴜꜱ");
        ItemStack item = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MINI_MESSAGE.deserialize(name));
            List<Component> lore = new ArrayList<>();
            for (String line : cfg.getStringList("upgrade-item.lore")) {
                lore.add(MINI_MESSAGE.deserialize(line));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createBaitItem(int amount) {
        FileConfiguration cfg = plugin.getConfig();
        Material mat = parseMaterial(cfg.getString("mutiara-to-bait.bait-material", "COD"), Material.COD);
        String name = cfg.getString("mutiara-to-bait.bait-name", "<gradient:#00F5D4:#00BBF9>ᴜᴍᴘᴀɴ ᴘᴀɴᴄɪɴɢ ᴊᴀᴠʀᴏᴄᴋ</gradient>");
        ItemStack item = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MINI_MESSAGE.deserialize(name));
            List<Component> lore = new ArrayList<>();
            for (String line : cfg.getStringList("mutiara-to-bait.bait-lore")) {
                lore.add(MINI_MESSAGE.deserialize(line));
            }
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public ItemStack createBlastPickaxe(boolean setExpirationNow) {
        FileConfiguration cfg = plugin.getConfig();
        Material mat = parseMaterial(cfg.getString("blast-pickaxe.material", "NETHERITE_PICKAXE"), Material.NETHERITE_PICKAXE);
        int amount = Math.max(1, cfg.getInt("blast-pickaxe.amount", 1));
        String name = cfg.getString("blast-pickaxe.name", "<gradient:#FF512F:#FFC837><bold>ʙʟᴀꜱᴛ 3x3 ᴘɪᴄᴋᴀxᴇ</bold></gradient>");
        boolean unbreakable = cfg.getBoolean("blast-pickaxe.unbreakable", true);

        long durationMillis = getBlastDurationMillis();
        long expiresAt = System.currentTimeMillis() + durationMillis;

        ItemStack item = new ItemStack(mat, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(MINI_MESSAGE.deserialize(name));
            meta.setUnbreakable(unbreakable);
            List<Component> lore = new ArrayList<>();
            for (String line : cfg.getStringList("blast-pickaxe.lore")) {
                lore.add(MINI_MESSAGE.deserialize(line));
            }
            if (setExpirationNow) {
                lore.add(MINI_MESSAGE.deserialize("<red>ʜᴀɴᴄᴜʀ ᴘᴀᴅᴀ: <white>" + EXPIRE_FORMATTER.format(Instant.ofEpochMilli(expiresAt)) + "</white></red>"));
                meta.getPersistentDataContainer().set(blastExpireKey, PersistentDataType.LONG, expiresAt);
            } else {
                lore.add(MINI_MESSAGE.deserialize("<yellow>ᴅᴜʀᴀꜱɪ: <white>" + formatDuration(durationMillis) + "</white></yellow>"));
            }
            meta.lore(lore);
            meta.addEnchant(Enchantment.EFFICIENCY, 3, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.getPersistentDataContainer().set(blastKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public void stampBlastPickaxeExpiration(ItemStack item) {
        if (item == null || !isBlastPickaxe(item)) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (pdc.has(blastExpireKey, PersistentDataType.LONG)) {
            return;
        }
        long expiresAt = System.currentTimeMillis() + getBlastDurationMillis();
        pdc.set(blastExpireKey, PersistentDataType.LONG, expiresAt);

        List<Component> lore = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("blast-pickaxe.lore")) {
            lore.add(MINI_MESSAGE.deserialize(line));
        }
        lore.add(MINI_MESSAGE.deserialize("<red>ʜᴀɴᴄᴜʀ ᴘᴀᴅᴀ: <white>" + EXPIRE_FORMATTER.format(Instant.ofEpochMilli(expiresAt)) + "</white></red>"));
        meta.lore(lore);
        item.setItemMeta(meta);
    }

    public boolean isBlastPickaxe(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        if (meta.getPersistentDataContainer().has(blastKey, PersistentDataType.BYTE)) {
            return true;
        }
        if (meta.hasDisplayName()) {
            String plain = PlainTextComponentSerializer.plainText().serialize(meta.displayName()).toLowerCase();
            return plain.contains("blast 3x3");
        }
        return false;
    }

    public boolean isBlastPickaxeExpired(ItemStack item) {
        if (!isBlastPickaxe(item)) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }
        Long expiresAt = meta.getPersistentDataContainer().get(blastExpireKey, PersistentDataType.LONG);
        if (expiresAt == null) {
            return false;
        }
        return System.currentTimeMillis() >= expiresAt;
    }

    public String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        if (days > 0) {
            return days + " hari " + hours + " jam";
        }
        if (hours > 0) {
            return hours + " jam " + minutes + " menit";
        }
        return Math.max(1L, minutes) + " menit";
    }

    public FileConfiguration getSourceConfig() {
        Plugin jf = Bukkit.getPluginManager().getPlugin("JavrockFish");
        return jf != null ? jf.getConfig() : plugin.getConfig();
    }

    public Material parseMaterial(String raw, Material fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        Material mat = Material.matchMaterial(raw.trim().toUpperCase());
        return mat != null ? mat : fallback;
    }
}

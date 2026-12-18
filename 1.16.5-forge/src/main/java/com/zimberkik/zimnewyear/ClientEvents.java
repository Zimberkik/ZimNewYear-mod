package com.zimberkik.zimnewyear;

import com.mojang.blaze3d.matrix.MatrixStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.TranslationTextComponent;
import net.minecraftforge.client.event.ClientChatEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public class ClientEvents {

    private static KeyBinding keyPoem;
    private static KeyBinding keyFireworks;
    private static KeyBinding keyPart2;
    private static KeyBinding keyAll;

    private static final List<String> PHRASES = new ArrayList<>();
    private static boolean poemActive = false;
    private static int phraseIndex = -1;
    private static int tickCounter = 0;
    private static int currentDelay = 0;
    private static double secondsPerChar = 0.14;
    private static boolean autoPart2 = false;

    private static final List<String> PHRASES2 = new ArrayList<>();
    private static boolean part2Active = false;
    private static int part2Index = -1;
    private static int part2Counter = 0;
    private static int part2Delay = 0;
    private static double part2SecPerChar = 0.16;
    private static int part2Countdown = -1;
    private static final int PART2_WAIT = 1200; // 60 сек после последней фразы поэмы

    private static boolean lanOpen = false;
    private static boolean cinematic = false;   // вся сюжетка: прячем весь HUD
    private static int chatTicks = 0;           // свой счётчик для отрисовки чата
    private static int fwCooldown = 0;
    private static final int FW_COOLDOWN = 100; // 5 сек между залпами
    private static int pendingManual = 0;       // отложенный ручной залп

    private static final int VOLLEY_SIZE = 6;
    private static final int VOLLEY_SAFE = 3;   // уменьшенный залп, если сценарный пришёл слишком рано

    private static final Random RAND = new Random();

    private static final int[] COLORS = {
            0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF,
            0xFF8000, 0x8000FF, 0xFFFFFF, 0x808080, 0x800000, 0x008000,
            0x000080, 0x808000, 0x800080, 0x008080
    };

    private static final int[] TYPES = {0, 1, 2, 3, 4};

    private static final String[] HIDE = {
            "summoned new",
            "played sound",
            "stopped sound",
            "local game hosted",
            "hosted on port",
            "opened to lan",
            "saved screenshot",
            "unknown or incomplete command",
            "unknown command",
            "see below for error",
            "incorrect argument",
            "--here",
            "-- here",
            "^^^",
            "/playsound",
            "/stopsound",
            "/summon firework_rocket"
    };

    public static void clientSetup(FMLClientSetupEvent event) {
        keyPoem = new KeyBinding("key.zimnewyear.poem", GLFW.GLFW_KEY_UNKNOWN, "key.categories.zimnewyear");
        keyFireworks = new KeyBinding("key.zimnewyear.fireworks", GLFW.GLFW_KEY_UNKNOWN, "key.categories.zimnewyear");
        keyPart2 = new KeyBinding("key.zimnewyear.part2", GLFW.GLFW_KEY_UNKNOWN, "key.categories.zimnewyear");
        keyAll = new KeyBinding("key.zimnewyear.all", GLFW.GLFW_KEY_UNKNOWN, "key.categories.zimnewyear");
        ClientRegistry.registerKeyBinding(keyPoem);
        ClientRegistry.registerKeyBinding(keyFireworks);
        ClientRegistry.registerKeyBinding(keyPart2);
        ClientRegistry.registerKeyBinding(keyAll);
        loadPhrases();
        loadPart2();
    }

    public static void setLanOpen(boolean value) {
        lanOpen = value;
    }

    private static void loadPhrases() {
        PHRASES.clear();
        int total = 0;
        try (InputStream in = ClientEvents.class.getResourceAsStream("/assets/zimnewyear/poem.txt")) {
            if (in == null) return;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("\uFEFF")) line = line.substring(1);
                if (line.trim().isEmpty()) continue;
                PHRASES.add(line);
                total += line.replaceAll("\u00A7.", "").length();
            }
        } catch (Exception ignored) {
        }
        if (total > 0) {
            secondsPerChar = 420.0 / total;
        }
    }

    private static void loadPart2() {
        PHRASES2.clear();
        int total = 0;
        try (InputStream in = ClientEvents.class.getResourceAsStream("/assets/zimnewyear/part2.txt")) {
            if (in == null) return;
            BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("\uFEFF")) line = line.substring(1);
                if (line.trim().isEmpty()) continue;
                PHRASES2.add(line);
                total += line.replaceAll("\u00A7.", "").length();
            }
        } catch (Exception ignored) {
        }
        if (total > 0) {
            part2SecPerChar = 420.0 / total;
        }
    }

    private static boolean inEnd() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.world == null) return false;
        ResourceLocation loc = mc.world.getDimensionKey().getLocation();
        return "minecraft".equals(loc.getNamespace()) && "the_end".equals(loc.getPath());
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        chatTicks++;

        if (fwCooldown > 0) {
            fwCooldown--;
            if (fwCooldown == 0 && pendingManual > 0) {
                pendingManual = 0;
                fireVolley(VOLLEY_SIZE);
            }
        }

        while (keyPoem.isPressed()) {
            keyPoem.setPressed(false);
            togglePoem();
        }
        while (keyFireworks.isPressed()) {
            keyFireworks.setPressed(false);
            manualFireworks();
        }
        while (keyPart2.isPressed()) {
            keyPart2.setPressed(false);
            togglePart2();
        }
        while (keyAll.isPressed()) {
            keyAll.setPressed(false);
            toggleAll();
        }

        if (poemActive) {
            tickCounter++;
            if (tickCounter >= currentDelay) {
                tickCounter = 0;
                showNextPhrase();
            }
        }

        if (part2Countdown > 0) {
            part2Countdown--;
            if (part2Countdown == 0) {
                startPart2();
            }
        }

        if (part2Active) {
            part2Counter++;
            if (part2Counter >= part2Delay) {
                part2Counter = 0;
                showNextPart2();
            }
        }

        // сюжетка доиграла — возвращаем хотбар и прицел
        if (cinematic && !poemActive && !part2Active && part2Countdown <= 0) {
            cinematic = false;
        }
    }

    @SubscribeEvent
    public static void onChat(ClientChatEvent event) {
        if (event.getMessage().contains("[00:00:00]")) {
            event.setCanceled(true);
            scriptedFireworks();
        }
    }

    @SubscribeEvent
    public static void onChatReceived(ClientChatReceivedEvent event) {
        if (shouldHide(event.getMessage())) {
            event.setCanceled(true);
        }
    }

    private static boolean shouldHide(ITextComponent message) {
        if (message instanceof TranslationTextComponent) {
            String key = ((TranslationTextComponent) message).getKey().toLowerCase(Locale.ROOT);
            if (key.startsWith("commands.publish.")
                    || key.startsWith("screenshot.")
                    || key.equals("commands.summon.success")
                    || key.startsWith("commands.playsound")
                    || key.startsWith("commands.stopsound")) {
                return true;
            }
        }
        String lower = message.getString().toLowerCase(Locale.ROOT);
        for (String h : HIDE) {
            if (lower.contains(h)) {
                return true;
            }
        }
        return false;
    }

    private static void togglePoem() {
        if (poemActive) {
            stopPoem();
            return;
        }
        startPoem(false);
    }

    private static void toggleAll() {
        if (poemActive || part2Active || part2Countdown > 0) {
            stopAll();
            return;
        }
        startPoem(true);
    }

    private static void startPoem(boolean auto) {
        if (PHRASES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!inEnd()) {
            warnNotEnd();
            return;
        }
        if (!lanOpen) {
            warnNoLan();
            return;
        }
        if (part2Active) {
            stopPart2();
        }
        autoPart2 = auto;
        cinematic = auto;   // чистый GUI только у полной сюжетки
        poemActive = true;
        phraseIndex = -1;
        tickCounter = 0;
        currentDelay = 100;
        part2Countdown = -1;
        playMusic();
    }

    private static void stopPoem() {
        poemActive = false;
        phraseIndex = -1;
        tickCounter = 0;
        part2Countdown = -1;
        autoPart2 = false;
        stopMusic();
    }

    private static void stopAll() {
        cinematic = false;
        stopPoem();
        stopPart2();
    }

    // во время полной сюжетки режем весь HUD целиком (включая HUD других модов)
    // и сами рисуем только чат — в нём идёт текст поэмы
    @SubscribeEvent
    public static void onOverlayPre(RenderGameOverlayEvent.Pre event) {
        if (!cinematic) return;
        Minecraft mc = Minecraft.getInstance();
        if (event.getType() == RenderGameOverlayEvent.ElementType.ALL) {
            event.setCanceled(true);
            if (mc.ingameGUI != null) {
                // опускаем чат примерно на 1/5 экрана — так читается лучше
                MatrixStack ms = event.getMatrixStack();
                ms.push();
                ms.translate(0.0D, mc.getMainWindow().getScaledHeight() / 5.0D, 0.0D);
                mc.ingameGUI.getChatGUI().func_238492_a_(ms, chatTicks);
                ms.pop();
            }
            return;
        }
        event.setCanceled(true);
    }

    private static void showNextPhrase() {
        phraseIndex++;
        if (phraseIndex >= PHRASES.size()) {
            poemActive = false;
            return;
        }
        String phrase = PHRASES.get(phraseIndex);
        showPhrase(phrase);
        currentDelay = delayFor(phrase);
        if (phrase.contains("[00:00:00]") || phrase.contains("С Новым Годом, Zimberkik")) {
            scriptedFireworks();
        }
        if (phraseIndex == PHRASES.size() - 1 && autoPart2) {
            part2Countdown = PART2_WAIT;
        }
    }

    private static int delayFor(String phrase) {
        int chars = phrase.replaceAll("\u00A7.", "").length();
        int ticks = (int) Math.round(chars * secondsPerChar * 20.0);
        return Math.max(20, ticks);
    }

    private static void togglePart2() {
        if (part2Active) {
            stopPart2();
        } else {
            startPart2();
        }
    }

    private static void startPart2() {
        if (PHRASES2.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!inEnd()) {
            warnNotEnd();
            return;
        }
        if (!lanOpen) {
            warnNoLan();
            return;
        }
        if (poemActive) {
            stopPoem();
        }
        part2Countdown = -1;
        part2Active = true;
        part2Index = -1;
        part2Counter = 0;
        part2Delay = 100;
        mc.player.sendChatMessage("/playsound zimnewyear:part2 master @s ~ ~ ~ 1 1 1");
    }

    private static void stopPart2() {
        part2Active = false;
        part2Index = -1;
        part2Counter = 0;
        part2Delay = 0;
        part2Countdown = -1;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !lanOpen) return;
        mc.player.sendChatMessage("/stopsound @s master zimnewyear:part2");
    }

    private static void showNextPart2() {
        part2Index++;
        if (part2Index >= PHRASES2.size()) {
            part2Active = false;
            return;
        }
        String line = PHRASES2.get(part2Index);
        showPhrase(line);
        part2Delay = delayForPart2(line);
        if (line.contains("Просто твори")) {
            scriptedFireworks();
        }
    }

    private static int delayForPart2(String line) {
        int chars = line.replaceAll("\u00A7.", "").length();
        int ticks = (int) Math.round(chars * part2SecPerChar * 20.0);
        return Math.max(20, ticks);
    }

    private static void showPhrase(String phrase) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.ingameGUI == null) return;
        mc.ingameGUI.getChatGUI().printChatMessage(parse(phrase));
    }

    private static ITextComponent parse(String s) {
        StringTextComponent root = new StringTextComponent("");
        StringBuilder buf = new StringBuilder();
        TextFormatting color = TextFormatting.WHITE;
        boolean italic = false;

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u00A7' && i + 1 < s.length()) {
                if (buf.length() > 0) {
                    root.appendSibling(styled(buf.toString(), color, italic));
                    buf.setLength(0);
                }
                char code = Character.toLowerCase(s.charAt(i + 1));
                switch (code) {
                    case '0': color = TextFormatting.BLACK; break;
                    case '1': color = TextFormatting.DARK_BLUE; break;
                    case '2': color = TextFormatting.DARK_GREEN; break;
                    case '3': color = TextFormatting.DARK_AQUA; break;
                    case '4': color = TextFormatting.DARK_RED; break;
                    case '5': color = TextFormatting.DARK_PURPLE; break;
                    case '6': color = TextFormatting.GOLD; break;
                    case '7': color = TextFormatting.GRAY; break;
                    case '8': color = TextFormatting.DARK_GRAY; break;
                    case '9': color = TextFormatting.BLUE; break;
                    case 'a': color = TextFormatting.GREEN; break;
                    case 'b': color = TextFormatting.AQUA; break;
                    case 'c': color = TextFormatting.RED; break;
                    case 'd': color = TextFormatting.LIGHT_PURPLE; break;
                    case 'e': color = TextFormatting.YELLOW; break;
                    case 'f': color = TextFormatting.WHITE; break;
                    case 'r': color = TextFormatting.WHITE; italic = false; break;
                    case 'o': italic = true; break;
                    default: break;
                }
                i++;
            } else {
                buf.append(c);
            }
        }
        if (buf.length() > 0) {
            root.appendSibling(styled(buf.toString(), color, italic));
        }
        return root;
    }

    private static StringTextComponent styled(String text, TextFormatting color, boolean italic) {
        StringTextComponent part = new StringTextComponent(text);
        part.mergeStyle(color);
        if (italic) part.mergeStyle(TextFormatting.ITALIC);
        return part;
    }

    private static void playMusic() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !lanOpen) return;
        mc.player.sendChatMessage("/playsound zimnewyear:poem master @s ~ ~ ~ 1 1 1");
    }

    private static void stopMusic() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !lanOpen) return;
        mc.player.sendChatMessage("/stopsound @s master zimnewyear:poem");
    }

    private static void warnNoLan() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.ingameGUI == null) return;
        mc.ingameGUI.getChatGUI().printChatMessage(
                new StringTextComponent("§cНе забудь открыть LAN, бро! §7Без него команды не работают."));
    }

    private static void warnNotEnd() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.ingameGUI == null) return;
        mc.ingameGUI.getChatGUI().printChatMessage(
                new StringTextComponent("§cТебе в Энд, бро! §7Здесь это не сработает."));
    }

    private static void manualFireworks() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!inEnd()) {
            warnNotEnd();
            return;
        }
        if (!lanOpen) {
            warnNoLan();
            return;
        }
        if (fwCooldown > 0) {
            pendingManual = 1;
            return;
        }
        fireVolley(VOLLEY_SIZE);
    }

    private static void scriptedFireworks() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (!inEnd()) {
            warnNotEnd();
            return;
        }
        if (!lanOpen) {
            warnNoLan();
            return;
        }
        int size = fwCooldown > 60 ? VOLLEY_SAFE : VOLLEY_SIZE;
        fireVolley(size);
    }

    private static void fireVolley(int size) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        fwCooldown = FW_COOLDOWN;
        for (int i = 0; i < size; i++) {
            spawnFirework(mc);
        }
    }

    private static void spawnFirework(Minecraft mc) {
        int type = TYPES[RAND.nextInt(TYPES.length)];
        int c1 = COLORS[RAND.nextInt(COLORS.length)];
        int c2 = COLORS[RAND.nextInt(COLORS.length)];
        int fade = COLORS[RAND.nextInt(COLORS.length)];
        boolean trail = RAND.nextBoolean();
        boolean flicker = RAND.nextBoolean();

        int dx = RAND.nextInt(13) - 6;
        int dy = 8 + RAND.nextInt(7);
        int dz = RAND.nextInt(13) - 6;
        int life = RAND.nextInt(10);

        String cmd = "/summon firework_rocket ~" + dx + " ~" + dy + " ~" + dz
                + " {LifeTime:" + life + ",FireworksItem:{id:firework_rocket,Count:1b,tag:{Fireworks:{Flight:1b,Explosions:["
                + "{Type:" + type + ",Colors:[I;" + c1 + "," + c2 + "],FadeColors:[I;" + fade + "],Trail:" + (trail ? 1 : 0) + "b,Flicker:" + (flicker ? 1 : 0) + "b}"
                + "]}}}}";
        mc.player.sendChatMessage(cmd);
    }
}

package me.prime.callbot;

import java.util.Random;
import java.util.Set;

final class NameGen {

    static final String[] SKIN_POOL = {
            "Notch", "jeb_", "Dinnerbone", "Dream", "Technoblade", "Sapnap", "GeorgeNotFound", "Skeppy",
            "BadBoyHalo", "Ranboo", "Tubbo_", "TommyInnit", "Quackity", "Punz", "Purpled", "Fundy", "Eret",
            "CaptainSparklez", "Grian", "MumboJumbo", "Xisuma", "Etho"
    };

    private static final String[] FIRST = {
            "Shadow", "Fello", "Pixel", "Dark", "Mega", "Epic", "Toxic", "Silent", "Ender", "Frost", "Blaze",
            "Lucky", "Sweaty", "Crazy", "Tiny", "Wild", "Rapid", "Hyper", "Ninja", "Cosmic", "Rusty", "Salty",
            "Fluffy", "Turbo", "Angry", "Lazy", "Funky", "Sneaky"
    };

    private static final String[] SECOND = {
            "Noob", "Hello", "Gamer", "Pro", "Slayer", "Wolf", "Blade", "Boy", "Craft", "Fox", "King", "Hunter",
            "Panda", "Tryhard", "Legend", "Storm", "Cat", "Bear", "Dude", "Bro", "Ghost", "Rider"
    };

    private static final String CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

    private NameGen() {
    }

    static String randomNick(Random r, int len, Set<String> used) {
        for (int attempt = 0; attempt < 50; attempt++) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < len; i++) {
                sb.append(CHARS.charAt(r.nextInt(CHARS.length())));
            }
            String n = sb.toString();
            if (used.add(n)) {
                return n;
            }
        }
        return "x" + r.nextInt(1000000);
    }

    static String randomLetters(Random r, int len, Set<String> used) {
        String letters = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int attempt = 0; attempt < 50; attempt++) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < len; i++) {
                sb.append(letters.charAt(r.nextInt(letters.length())));
            }
            String name = sb.toString();
            if (used.add(name)) {
                return name;
            }
        }
        return "Nul" + r.nextInt(1000000);
    }

    static String realistic(Random r, Set<String> used) {
        for (int attempt = 0; attempt < 60; attempt++) {
            String a = FIRST[r.nextInt(FIRST.length)];
            String b = SECOND[r.nextInt(SECOND.length)];
            String n;
            switch (r.nextInt(4)) {
                case 0:
                    n = a + b;
                    break;
                case 1:
                    n = a + b + (10 + r.nextInt(90));
                    break;
                case 2:
                    n = a + "_" + b;
                    break;
                default:
                    n = a.toLowerCase() + b + r.nextInt(10);
                    break;
            }
            if (n.length() <= 16 && used.add(n)) {
                return n;
            }
        }
        return randomNick(r, 12, used);
    }
}

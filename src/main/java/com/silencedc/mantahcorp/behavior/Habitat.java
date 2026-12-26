package com.silencedc.mantahcorp.behavior;

import com.silencedc.mantahcorp.dome.ClimatePreset;

import java.util.HashMap;
import java.util.Map;

/** Which climate each species likes. Whoever is not listed likes it warm and green. */
public final class Habitat {
    private static final Map<String, ClimatePreset> HABITATS = new HashMap<>();

    static {
        put(ClimatePreset.TROPICAL, "brachiosaurus", "diplodocus", "apatosaurus", "mamenchisaurus", "dreadnoughtus", "patagotitan", "gallimimus", "ornithomimus",
                "giganotosaurus", "indominus", "raphusrex", "spinoraptor", "ankylodocus", "dodo", "pteranodon", "ludodactylus", "tropeognathus", "cearadactylus",
                "moganopterus", "zhenyuanopterus", "quetzalcoatlus", "quetzal");
        put(ClimatePreset.DESERT, "velociraptor", "velociraptorblue", "velociraptorcharlie", "velociraptordelta", "velociraptorecho", "blue", "charlie", "delta", "echo",
                "oviraptor", "protoceratops", "achillobator", "alvarezsaurus", "segisaurus", "herrerasaurus", "rugops", "carcharodontosaurus", "mussaurus", "postosuchus", "titanis");
        put(ClimatePreset.SWAMP, "spinosaurus", "baryonyx", "suchomimus", "deinosuchus", "ouranosaurus", "nigersaurus", "edmontosaurus", "hadrosaurus", "iguanodon",
                "parasaurolophus", "crassigyrinus", "diplocaulus", "beelzebufo", "dimetrodon", "arsinoitherium", "leptictidium");
        put(ClimatePreset.RAINFOREST, "dilophosaurus", "compsognathus", "carnotaurus", "indoraptor", "metriacanthosaurus", "microraptor", "dimorphodon", "therizinosaurus",
                "majungasaurus", "corythosaurus", "lambeosaurus", "sinoceratops");
        put(ClimatePreset.REDWOOD, "tyrannosaurus", "triceratops", "stegosaurus", "allosaurus", "ceratosaurus", "coelurus", "othnielia", "hypsilophodon", "microceratus",
                "guanlong", "proceratosaurus", "pachycephalosaurus", "ankylosaurus", "styracosaurus", "chasmosaurus", "maiasaura", "hyaenodon", "megatherium", "troodon",
                "camarasaurus", "deinotherium", "paraceratherium", "vectipelta", "chilesaurus");
        put(ClimatePreset.ARCTIC, "mammoth", "elasmotherium", "smilodon", "kairuku", "leaellynasaura");
    }

    private static void put(ClimatePreset climate, String... species) {
        for (String name : species) {
            if (HABITATS.put(name, climate) != null) {
                throw new IllegalStateException(name + " is listed twice");
            }
        }
    }

    private static String name(String species) {
        return species.substring(species.indexOf(':') + 1);
    }

    /** @param species its name in the game, like jurassicreborn:triceratops */
    public static ClimatePreset of(String species) {
        return HABITATS.getOrDefault(name(species), ClimatePreset.TROPICAL);
    }

    public static boolean knows(String species) {
        return HABITATS.containsKey(name(species));
    }

    private Habitat() {}
}

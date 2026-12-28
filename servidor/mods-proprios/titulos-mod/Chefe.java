package minhaserver.titulos;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

/**
 * Os dados de cada chefe de evento. Para criar um: uma entrada aqui, os golpes em Chefes.segundo,
 * o poder do item em Reliquia e os textos nos dois arquivos de lang.
 */
enum Chefe {
    ROTTEN_KING(EntityTypes.ZOMBIE, chefe -> {
        chefe.pressa = 1.25;
        chefe.arma = Items.AIR;
        chefe.cabeca = Items.ZOMBIE_HEAD;
        chefe.reliquia = List.of(Items.GOLDEN_HELMET);
    }),
    STORM_ARCHER(EntityTypes.SKELETON, chefe -> {
        chefe.lutaDeLonge = true;
        chefe.arma = Items.BOW;
        chefe.cabeca = Items.SKELETON_SKULL;
        chefe.reliquia = List.of(Items.BOW);
    }),
    PHANTOM_SPIDER(EntityTypes.SPIDER, chefe -> {
        chefe.crescimento = 0.6;
        chefe.cabecaDeOutro = Items.CREEPER_HEAD;
        chefe.reliquia = List.of(Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
    }),
    EXECUTIONER(EntityTypes.WITHER_SKELETON, chefe -> {
        chefe.arma = Items.NETHERITE_SWORD;
        chefe.cabeca = Items.WITHER_SKELETON_SKULL;
        chefe.reliquia = List.of(Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);
    }),
    WARLORD(EntityTypes.VINDICATOR, chefe -> {
        chefe.arma = Items.NETHERITE_AXE;
        chefe.rosto = "illager/vindicator";
        chefe.cabecaDeOutro = Items.PIGLIN_HEAD;
        chefe.reliquia = List.of(Items.IRON_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE);
    }),
    INVOKER(EntityTypes.EVOKER, chefe -> {
        chefe.lutaDeLonge = true;
        chefe.arma = Items.AIR;
        chefe.rosto = "illager/evoker";
        chefe.reliquia = List.of(Items.POISONOUS_POTATO);
    }),
    EMBER_TYRANT(EntityTypes.BLAZE, chefe -> {
        chefe.nosso = true;
        chefe.lutaDeLonge = true;
        chefe.reliquia = List.of(Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
    }),
    IRON_COLOSSUS(EntityTypes.IRON_GOLEM, chefe -> {
        chefe.nosso = true;
        chefe.pressa = 0.8;
        chefe.crescimento = 0.6;
        chefe.reliquia = List.of(Items.SHIELD);
    }),
    PLAGUE_WITCH(EntityTypes.WITCH, chefe -> {
        chefe.nosso = true;
        chefe.lutaDeLonge = true;
        chefe.reliquia = List.of(Items.POISONOUS_POTATO);
    }),
    WAR_BEAR(EntityTypes.POLAR_BEAR, chefe -> {
        chefe.nosso = true;
        chefe.crescimento = 0.6;
        chefe.reliquia = List.of(Items.IRON_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE);
    }),
    FROST_LORD(EntityTypes.STRAY, chefe -> {
        chefe.nosso = true;
        chefe.arma = Items.DIAMOND_SWORD;
        chefe.reliquia = List.of(Items.IRON_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR);
    }),
    DROWNED_CAPTAIN(EntityTypes.DROWNED, chefe -> {
        chefe.nosso = true;
        chefe.arma = Items.TRIDENT;
        chefe.rosto = "zombie/drowned";
        chefe.reliquia = List.of(Items.TRIDENT);
    }),
    WALKING_BOMB(EntityTypes.CREEPER, chefe -> {
        chefe.nosso = true;
        chefe.cabeca = Items.CREEPER_HEAD;
        chefe.reliquia = List.of(Items.CROSSBOW);
    }),
    MIRROR_MASTER(EntityTypes.ILLUSIONER, chefe -> {
        chefe.nosso = true;
        chefe.lutaDeLonge = true;
        chefe.rosto = "illager/illusioner";
        chefe.reliquia = List.of(Items.IRON_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS);
    }),
    GELATIN_KING(EntityTypes.SLIME, chefe -> {
        chefe.nosso = true;
        chefe.reliquia = List.of(Items.IRON_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS);
    }),
    SAND_PHARAOH(EntityTypes.HUSK, chefe -> {
        chefe.nosso = true;
        chefe.arma = Items.GOLDEN_SPEAR;
        chefe.rosto = "zombie/husk";
        chefe.reliquia = List.of(Items.POISONOUS_POTATO);
    });

    final EntityType<? extends Mob> bicho;
    boolean nosso;                     // luta pelas regras de Chefes, e nao pela inteligencia do jogo
    boolean lutaDeLonge;               // nao teleporta para perto de quem foge, e some quando apanha
    double pressa = 1;
    double crescimento = 1;            // bicho que ja e grande cresce menos com o nivel
    Item arma;                         // com arma vem capacete. AIR: so o capacete
    Item cabeca = Items.AIR;
    Item cabecaDeOutro = Items.AIR;    // o premio, quando o jogo nao tem a cabeca deste bicho
    String rosto;                      // desenho para o guia por numa cabeca de jogador
    List<Item> reliquia;               // um item so, ou o de ferro, o de diamante e o de netherita

    Chefe(EntityType<? extends Mob> bicho, Consumer<Chefe> dados) {
        this.bicho = bicho;
        dados.accept(this);
    }

    String chave() {
        return name().toLowerCase(Locale.ROOT);
    }

    MutableComponent nome() {
        return Component.translatable("titulos.chefe." + chave());
    }

    double tamanho(double doNivel) {
        // O slime usado e o menor, que nao se divide ao morrer.
        if (this == GELATIN_KING) return doNivel * 2.6;
        return 1 + (doNivel - 1) * crescimento;
    }

    Item ovo() {
        return SpawnEggItem.byId(bicho).map(Holder::value).orElse(Items.ENDER_EYE);
    }

    Item itemDaReliquia(int nivel) {
        if (reliquia.size() == 1 || nivel < 3) return reliquia.getFirst();
        return nivel < 5 ? reliquia.get(1) : reliquia.get(2);
    }
}

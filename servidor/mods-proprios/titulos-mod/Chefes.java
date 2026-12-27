package minhaserver.titulos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * A luta dos chefes que nao usam a inteligencia do bicho do jogo: aqui eles andam, batem e fazem o golpe proprio.
 * Quase todo golpe marca o lugar um segundo antes, para dar tempo de sair. Nenhum mexe em bloco.
 */
final class Chefes {
    private static final int NEVASCA = 4, GOLPES_NO_PAVIO = 4;

    private record Marca(Vec3 onde, double raio, double forca, ParticleOptions brilho, SoundEvent som, Consumer<ServerPlayer> efeito) {}

    private static final Random SORTE = new Random();
    private static final List<Marca> MARCAS = new ArrayList<>();
    private static final Map<UUID, Vec3> ONDE = new HashMap<>();
    private static Mob ele;
    private static Invasor.Tipo tipo;
    private static int nivel, luta, parado, bebendo, nevasca, pavio, golpes, pedacos;
    private static Vec3 investida;

    static void nasceu(Mob quem, Invasor.Tipo t, int n) {
        ele = quem;
        tipo = t;
        nivel = n;
        luta = parado = bebendo = nevasca = pavio = golpes = pedacos = 0;
        investida = null;
        MARCAS.clear();
        ONDE.clear();
        if (t.nosso) quem.removeAllGoals(g -> true);
    }

    static boolean longe(Invasor.Tipo t) {
        return t == Invasor.Tipo.EMBER_TYRANT || t == Invasor.Tipo.PLAGUE_WITCH || t == Invasor.Tipo.MIRROR_MASTER;
    }

    // ---- o que acontece quando batem nele

    /** Devolve se o golpe vale. */
    static boolean leva(DamageSource golpe) {
        if (golpe.is(DamageTypes.DROWN)) return false;      // agua e chuva machucam alguns bichos
        if (tipo != Invasor.Tipo.SAND_PHARAOH || !(golpe.getEntity() instanceof ServerPlayer) || lacaios().isEmpty()) return true;
        mundo().sendParticles(ParticleTypes.WAX_ON, ele.getX(), ele.getY(0.6), ele.getZ(), 12, 0.5, 0.8, 0.5, 0);
        som(SoundEvents.SHIELD_BLOCK.value(), 0.7f);
        return false;
    }

    static void levou(DamageSource golpe, float tirou) {
        if (!(golpe.getEntity() instanceof ServerPlayer j)) return;
        switch (tipo) {
            case IRON_COLOSSUS -> {
                Vec3 frente = Vec3.directionFromRotation(0, ele.yBodyRot), lado = j.position().subtract(ele.position()).multiply(1, 0, 1).normalize();
                if (frente.dot(lado) < 0) return;
                ele.heal(tirou / 2);
                som(SoundEvents.ANVIL_LAND, 1.6f);
            }
            case PLAGUE_WITCH -> {
                if (bebendo == 0) return;
                bebendo = 0;
                som(SoundEvents.GLASS_BREAK, 1);
            }
            case WALKING_BOMB -> {
                if (pavio == 0 || ++golpes < GOLPES_NO_PAVIO) return;
                pavio = 0;
                parar(4);
                som(SoundEvents.FIRE_EXTINGUISH, 1);
            }
            case GELATIN_KING -> {
                int perdidos = (int) (10 - 10 * ele.getHealth() / ele.getMaxHealth());
                if (perdidos <= pedacos) return;
                pedacos = perdidos;
                Invasor.chamar(EntityTypes.SLIME, Math.min(nivel, lacaios().size() + 1));
            }
            default -> { }
        }
    }

    /** Quem estoura uma copia do Mestre dos Espelhos fica cego por um instante. */
    static void lacaioMorreu(Entity e, DamageSource golpe) {
        if (ele == null || tipo != Invasor.Tipo.MIRROR_MASTER || !(golpe.getEntity() instanceof ServerPlayer j) || !(e.level() instanceof ServerLevel m)) return;
        m.sendParticles(ParticleTypes.WITCH, e.getX(), e.getY(0.5), e.getZ(), 40, 0.4, 0.8, 0.4, 0.1);
        m.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.5f, 1.3f);
        Invasor.efeito(j, MobEffects.BLINDNESS, 3, 0);
    }

    // ---- a luta

    /** As marcas caem mesmo que ele esteja ocupado com outro golpe. */
    static void cair(ServerLevel m) {
        if (MARCAS.isEmpty()) return;
        List<Marca> agora = new ArrayList<>(MARCAS);
        MARCAS.clear();
        List<ServerPlayer> ja = new ArrayList<>();      // varias marcas juntas contam uma vez so
        for (Marca k : agora) {
            m.sendParticles(k.brilho, k.onde.x, k.onde.y + 0.5, k.onde.z, (int) (k.raio * 25), k.raio / 2, 0.8, k.raio / 2, 0.08);
            m.playSound(null, k.onde.x, k.onde.y, k.onde.z, k.som, SoundSource.HOSTILE, 1.2f, 0.9f);
            for (ServerPlayer j : m.players()) {
                if (!j.isAlive() || j.isSpectator() || ja.contains(j) || Math.abs(j.getY() - k.onde.y) > 3) continue;
                if (Math.hypot(j.getX() - k.onde.x, j.getZ() - k.onde.z) > k.raio) continue;
                ja.add(j);
                bater(j, k.forca);
                k.efeito.accept(j);
            }
        }
    }

    static void segundo(ServerLevel m, ServerPlayer alvo, double longe, int pressa) {
        luta++;
        if (parado > 0) {
            ele.getNavigation().stop();
            m.sendParticles(ParticleTypes.CRIT, ele.getX(), ele.getY() + ele.getBbHeight(), ele.getZ(), 10, 0.5, 0.1, 0.5, 0.1);
            if (--parado == 0) Invasor.armadura(true);
            return;
        }
        ele.getLookControl().setLookAt(alvo, 90, 90);
        switch (tipo) {
            case EMBER_TYRANT -> {
                distancia(alvo, longe);
                if (luta % (4 - pressa) == 0) chover(2.2, 1, ParticleTypes.FLAME, SoundEvents.FIRECHARGE_USE, j -> j.igniteForSeconds(3));
                if (nivel >= 3 && luta % 9 == 5) anel(6, 2.5, 1, ParticleTypes.LAVA, SoundEvents.FIRECHARGE_USE, j -> j.igniteForSeconds(3));
            }
            case IRON_COLOSSUS -> {
                if (luta % (6 - pressa) == 0 && longe < 20) {
                    Vec3 d = rumo(alvo);
                    for (int i = 1; i <= 6; i++) marcar(ele.position().add(d.scale(i * 3)), 2.2, 1, ParticleTypes.EXPLOSION, SoundEvents.MACE_SMASH_GROUND_HEAVY, j -> Invasor.empurrar(j, 0.4, 0.9));
                    parado = 3;      // sem perder a armadura: a chance e chegar nas costas
                    som(SoundEvents.IRON_GOLEM_ATTACK, 0.6f);
                } else {
                    andar(alvo, 1);
                    if (perto(alvo)) Invasor.empurrar(alvo, 0.8, 0.6);
                }
            }
            case PLAGUE_WITCH -> {
                if (bebendo > 0) {
                    ele.getNavigation().stop();
                    m.sendParticles(ParticleTypes.HAPPY_VILLAGER, ele.getX(), ele.getY(0.7), ele.getZ(), 20, 0.5, 0.6, 0.5, 0);
                    som(SoundEvents.WITCH_DRINK, 1);
                    if (--bebendo == 0) ele.heal(ele.getMaxHealth() * 0.06f);
                    return;
                }
                distancia(alvo, longe);
                if (luta % 15 == 10) bebendo = 3;
                else if (luta % (4 - pressa) == 0) {
                    chover(2.5, 0.6, ParticleTypes.WITCH, SoundEvents.SPLASH_POTION_BREAK, j -> {
                        Invasor.efeito(j, MobEffects.POISON, 3 + nivel, nivel >= 4 ? 1 : 0);
                        if (nivel >= 3) Invasor.efeito(j, MobEffects.WEAKNESS, 4, 0);
                    });
                }
            }
            case WAR_BEAR -> {
                if (investida != null) {
                    investir(m);
                } else if (luta % (8 - pressa) == 0 && longe > 4) {
                    investida = rumo(alvo);
                    ele.getNavigation().stop();
                    for (int i = 1; i <= 14; i++) m.sendParticles(ParticleTypes.CLOUD, ele.getX() + investida.x * i, ele.getY() + 0.3, ele.getZ() + investida.z * i, 4, 0.4, 0.1, 0.4, 0);
                    som(SoundEvents.POLAR_BEAR_WARNING, 0.6f);
                } else {
                    andar(alvo, 1.1);
                    perto(alvo);
                }
            }
            case FROST_LORD -> {
                andar(alvo, 1);
                if (perto(alvo)) Invasor.efeito(alvo, MobEffects.SLOWNESS, 2, 0);
                if (nevasca > 0) {
                    nevar(m);
                } else if (luta % 14 == 8) {
                    nevasca = NEVASCA;
                    ONDE.clear();
                    for (ServerPlayer j : Invasor.perto(24)) j.sendOverlayMessage(Component.translatable("titulos.nevasca").withStyle(ChatFormatting.AQUA));
                    som(SoundEvents.BREEZE_IDLE_GROUND, 0.5f);
                } else if (luta % (5 - pressa) == 0) {
                    chover(2.5, 0.8, ParticleTypes.SNOWFLAKE, SoundEvents.GLASS_BREAK, Chefes::gelar);
                }
            }
            case DROWNED_CAPTAIN -> {
                andar(alvo, 1);
                perto(alvo);
                if (luta % (9 - pressa) == 0) {
                    for (ServerPlayer j : Invasor.perto(20)) if (j.distanceTo(ele) > 4) Invasor.puxar(j);
                    marcar(ele.position(), 5, 1.2, ParticleTypes.SPLASH, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, j -> Invasor.empurrar(j, 1, 0.5));
                } else if (luta % 5 == 2) {
                    chover(2, 0.7, ParticleTypes.BUBBLE_POP, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, j -> Invasor.empurrar(j, 0.1, 1.1));
                }
            }
            case WALKING_BOMB -> {
                if (pavio > 0) {
                    ele.getNavigation().stop();
                    if (--pavio == 0) explodir(m);
                    else chiar(m);
                } else if (luta % (10 - pressa * 2) == 0) {
                    pavio = 3;
                    golpes = 0;
                    chiar(m);
                } else {
                    andar(alvo, 1.2);
                    perto(alvo);
                    if (nivel >= 3 && luta % 4 == 1) chover(2, 0.7, ParticleTypes.EXPLOSION, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, j -> { });
                }
            }
            case MIRROR_MASTER -> {
                distancia(alvo, longe);
                if (luta % 18 == 1) copiar(m);
                List<Entity> copias = lacaios();
                if (luta % 6 == 4 && !copias.isEmpty()) trocar(copias.get(SORTE.nextInt(copias.size())));
                for (Entity e : copias) {
                    if (!(e instanceof Mob c)) continue;
                    c.getNavigation().moveTo(alvo, 1);
                    if (c.distanceTo(alvo) < 2.5 + c.getBbWidth() / 2) bater(alvo, 0.3);
                }
                if (luta % (4 - pressa) == 0) chover(2, 0.9, ParticleTypes.END_ROD, SoundEvents.ILLUSIONER_CAST_SPELL, j -> { });
            }
            case GELATIN_KING -> {
                if (luta % (3 - pressa) == 0) {
                    Invasor.saltar(alvo);
                    marcar(alvo.position(), 3, 1, ParticleTypes.ITEM_SLIME, SoundEvents.SLIME_ATTACK, j -> Invasor.empurrar(j, 0.9, 0.6));
                } else {
                    perto(alvo);
                }
            }
            case SAND_PHARAOH -> {
                andar(alvo, 1);
                perto(alvo);
                // Os guardas somem sozinhos: um perdido num buraco nao pode deixar ele protegido para sempre.
                if (luta % 25 == 3) Invasor.chamar(EntityTypes.HUSK, nivel);
                else if (luta % 25 == 23) lacaios().forEach(Entity::discard);
                if (luta % (5 - pressa) == 0) {
                    chover(3, 0.6, ParticleTypes.WHITE_ASH, SoundEvents.SAND_BREAK, j -> {
                        Invasor.efeito(j, MobEffects.SLOWNESS, 3, 2);
                        if (nivel >= 4) Invasor.efeito(j, MobEffects.BLINDNESS, 2, 0);
                    });
                }
            }
            default -> { }
        }
    }

    // ---- golpes

    private static ServerLevel mundo() {
        return (ServerLevel) ele.level();
    }

    private static void som(SoundEvent qual, float tom) {
        mundo().playSound(null, ele.getX(), ele.getY(), ele.getZ(), qual, SoundSource.HOSTILE, 2, tom);
    }

    private static List<Entity> lacaios() {
        return mundo().getEntities((Entity) null, ele.getBoundingBox().inflate(64), e -> e.isAlive() && e.entityTags().contains(Invasor.LACAIO));
    }

    private static void bater(ServerPlayer j, double forca) {
        j.hurtServer(mundo(), mundo().damageSources().mobAttack(ele), (float) (Invasor.dano() * forca));
    }

    private static Vec3 rumo(Entity alvo) {
        return alvo.position().subtract(ele.position()).multiply(1, 0, 1).normalize();
    }

    private static void andar(ServerPlayer alvo, double pressa) {
        ele.getNavigation().moveTo(alvo, pressa);
    }

    /** Bate em quem estiver ao alcance do braco. */
    private static boolean perto(ServerPlayer alvo) {
        if (alvo.distanceTo(ele) > 2 + ele.getBbWidth() / 2 || !ele.hasLineOfSight(alvo)) return false;
        ele.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
        bater(alvo, 1);
        return true;
    }

    /** Fica entre 7 e 16 blocos da pessoa. */
    private static void distancia(ServerPlayer alvo, double longe) {
        if (longe > 16) andar(alvo, 1);
        else if (longe < 7) {
            Vec3 p = ele.position().subtract(rumo(alvo).scale(8));
            ele.getNavigation().moveTo(p.x, p.y, p.z, 1.1);
        } else ele.getNavigation().stop();
    }

    private static void marcar(Vec3 onde, double raio, double forca, ParticleOptions brilho, SoundEvent som, Consumer<ServerPlayer> efeito) {
        MARCAS.add(new Marca(onde, raio, forca, brilho, som, efeito));
        for (int i = 0; i < 24; i++) {
            double v = Math.PI * 2 * i / 24;
            mundo().sendParticles(ParticleTypes.FLAME, onde.x + Math.cos(v) * raio, onde.y + 0.2, onde.z + Math.sin(v) * raio, 1, 0, 0, 0, 0);
        }
        mundo().sendParticles(brilho, onde.x, onde.y + 0.2, onde.z, 8, raio / 3, 0.1, raio / 3, 0);
    }

    /** Uma marca debaixo de cada pessoa e, nos niveis altos, outras em volta. */
    private static void chover(double raio, double forca, ParticleOptions brilho, SoundEvent som, Consumer<ServerPlayer> efeito) {
        for (ServerPlayer j : Invasor.perto(30)) {
            if (j.isCreative()) continue;
            marcar(j.position(), raio, forca, brilho, som, efeito);
            for (int i = 0; i < nivel / 2; i++) {
                double v = SORTE.nextDouble() * Math.PI * 2, d = raio + 1 + SORTE.nextDouble() * 3;
                marcar(j.position().add(Math.cos(v) * d, 0, Math.sin(v) * d), raio, forca, brilho, som, efeito);
            }
        }
    }

    private static void anel(int longe, double raio, double forca, ParticleOptions brilho, SoundEvent som, Consumer<ServerPlayer> efeito) {
        for (int i = 0; i < 8; i++) {
            double v = Math.PI * i / 4;
            marcar(ele.position().add(Math.cos(v) * longe, 0, Math.sin(v) * longe), raio, forca, brilho, som, efeito);
        }
    }

    /** Fica tonto, sem armadura. E a hora de bater. */
    private static void parar(int segundos) {
        parado = segundos;
        Invasor.armadura(false);
    }

    private static void investir(ServerLevel m) {
        Vec3 d = investida, de = ele.position();
        investida = null;
        ele.setDeltaMovement(d.x * 2.4, 0.2, d.z * 2.4);
        ele.needsSync = true;
        som(SoundEvents.RAVAGER_ROAR, 1);
        for (ServerPlayer j : Invasor.perto(18)) {
            Vec3 ate = j.position().subtract(de);
            double frente = ate.multiply(1, 0, 1).dot(d);
            if (frente < 0 || frente > 14 || Math.abs(ate.y) > 3 || ate.multiply(1, 0, 1).subtract(d.scale(frente)).length() > 1.2 + ele.getBbWidth() / 2) continue;
            bater(j, 1.4);
            Invasor.empurrar(j, 1.8, 0.6);
        }
        parar(3);
    }

    private static void gelar(ServerPlayer j) {
        Invasor.efeito(j, MobEffects.SLOWNESS, 3, nivel >= 3 ? 2 : 1);
        j.setTicksFrozen(Math.max(j.getTicksFrozen(), 200));
    }

    /** Quem ficar no lugar congela. */
    private static void nevar(ServerLevel m) {
        nevasca--;
        for (ServerPlayer j : Invasor.perto(24)) {
            m.sendParticles(ParticleTypes.SNOWFLAKE, j.getX(), j.getY() + 2, j.getZ(), 50, 4, 1.5, 4, 0.05);
            Vec3 antes = ONDE.put(j.getUUID(), j.position());
            if (antes == null || antes.subtract(j.position()).horizontalDistance() > 2) continue;
            bater(j, 0.5);
            gelar(j);
        }
    }

    private static void chiar(ServerLevel m) {
        som(SoundEvents.CREEPER_PRIMED, 0.6f);
        for (int i = 0; i < 40; i++) {
            double v = Math.PI * i / 20;
            m.sendParticles(ParticleTypes.FLAME, ele.getX() + Math.cos(v) * alcance(), ele.getY() + 0.2, ele.getZ() + Math.sin(v) * alcance(), 1, 0, 0, 0, 0);
        }
        m.sendParticles(ParticleTypes.LARGE_SMOKE, ele.getX(), ele.getY() + ele.getBbHeight(), ele.getZ(), 20, 0.3, 0.3, 0.3, 0.02);
    }

    private static double alcance() {
        return 5 + nivel * 0.6;
    }

    /** So o clarao e o barulho: nao quebra bloco. */
    private static void explodir(ServerLevel m) {
        m.sendParticles(ParticleTypes.EXPLOSION_EMITTER, ele.getX(), ele.getY() + 1, ele.getZ(), 3, 1.5, 0.5, 1.5, 0);
        som(SoundEvents.GENERIC_EXPLODE.value(), 0.8f);
        for (ServerPlayer j : Invasor.perto(alcance())) {
            if (Math.abs(j.getY() - ele.getY()) > 5) continue;
            bater(j, 1.7);
            Invasor.empurrar(j, 1.6, 0.7);
        }
        parar(2);
    }

    private static void copiar(ServerLevel m) {
        for (int i = lacaios().size(); i < nivel + 1; i++) {
            Mob c = EntityTypes.ILLUSIONER.create(m, EntitySpawnReason.EVENT);
            if (c == null) return;
            c.addTag(Invasor.LACAIO);
            double v = SORTE.nextDouble() * Math.PI * 2;
            c.snapTo(ele.getX() + Math.cos(v) * 2, ele.getY() + 0.1, ele.getZ() + Math.sin(v) * 2);
            c.removeAllGoals(g -> true);
            c.setCustomName(ele.getCustomName());
            c.setGlowingTag(true);
            for (var a : List.<Holder<net.minecraft.world.entity.ai.attributes.Attribute>>of(Attributes.SCALE, Attributes.MOVEMENT_SPEED)) c.getAttribute(a).setBaseValue(ele.getAttributeBaseValue(a));
            m.addFreshEntity(c);
        }
        som(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1);
    }

    private static void trocar(Entity copia) {
        Vec3 a = ele.position(), b = copia.position();
        ele.teleportTo(b.x, b.y, b.z);
        copia.teleportTo(a.x, a.y, a.z);
        for (Vec3 p : List.of(a, b)) mundo().sendParticles(ParticleTypes.CLOUD, p.x, p.y + 1, p.z, 25, 0.4, 0.8, 0.4, 0.02);
        som(SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.2f);
    }
}

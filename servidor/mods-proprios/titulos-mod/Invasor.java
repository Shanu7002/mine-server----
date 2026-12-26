package minhaserver.titulos;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Chefes de evento: de tempos em tempos um aparece num ponto do mapa, parado, com aviso no chat e no Discord.
 * Acorda quando alguem chega perto ou quando leva qualquer dano. Se ninguem aparecer em 10 minutos, vai embora.
 * Sao bichos do proprio jogo com golpes nossos, e nenhum golpe quebra bloco. A forca depende so do nivel.
 */
final class Invasor {
    private static final int RAIO_DO_MAPA = 3000, LONGE_DO_SPAWN = 200, LONGE_DE_CASA = 150;
    private static final int PERTO_DE_ALGUEM = 300, ATE = 1200;          // para dar tempo de chegar a pe
    private static final int ACORDA = 150, ESPERA = 600;                 // blocos e segundos
    private static final int PRIMEIRO = 20 * 60, INTERVALO = 60 * 60;    // segundos com alguem jogando
    private static final long TERRENO_USADO = 20 * 60 * 20;              // 20 minutos de gente por perto: pode ser casa
    static final String MARCA = "titulos_invasor", LACAIO = "titulos_lacaio";

    private static final int[] SORTEIO = {35, 27, 20, 12, 6};            // chance de cada nivel, em %
    private static final double[] VIDA = {80, 180, 380, 700, 1000}, DANO = {5, 8, 12, 17, 23}, ARMADURA = {2, 6, 10, 15, 20};
    private static final double[] TAMANHO = {1.3, 1.5, 1.8, 2.1, 2.5}, VELOCIDADE = {0.27, 0.29, 0.31, 0.33, 0.35};
    private static final int[] XP = {100, 300, 700, 1500, 3000};

    enum Tipo {
        ROTTEN_KING(EntityTypes.ZOMBIE), STORM_ARCHER(EntityTypes.SKELETON), PHANTOM_SPIDER(EntityTypes.SPIDER),
        EXECUTIONER(EntityTypes.WITHER_SKELETON), WARLORD(EntityTypes.VINDICATOR);

        final EntityType<? extends Mob> bicho;

        Tipo(EntityType<? extends Mob> bicho) {
            this.bicho = bicho;
        }

        MutableComponent nome() {
            return Component.translatable("titulos.chefe." + name().toLowerCase(Locale.ROOT));
        }
    }

    private static final Random SORTE = new Random();
    private static Mob ele;
    private static Tipo tipo;
    private static int nivel, sozinho, luta, falta = PRIMEIRO, semBater;
    private static boolean acordado;
    private static ServerBossEvent barra;
    private static BlockPos lugar;     // escolhido, esperando o mapa carregar
    private static Vec3 raio;      // onde o raio do Senhor da Guerra vai cair no proximo segundo

    static boolean ehEle(Entity e) {
        return e == ele;
    }

    static void ligar() {
        CommandRegistrationCallback.EVENT.register((comandos, registros, ambiente) -> {
            var qualNivel = Commands.argument("level", IntegerArgumentType.integer(1, 5)).executes(c -> testar(c, sorteado()));
            for (Tipo t : Tipo.values()) qualNivel.then(Commands.literal(t.name().toLowerCase(Locale.ROOT)).executes(c -> testar(c, t)));
            comandos.register(Commands.literal("boss").executes(c -> onde(c.getSource()))
                    .then(Commands.literal("spawn").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).then(qualNivel))
                    .then(Commands.literal("remove").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
                        if (ele != null) sumir(true);
                        return 1;
                    })));
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, golpe, bruto, tirou, bloqueou) -> {
            if (e == ele && !acordado) acordar();
            if (ele != null && golpe.getEntity() == ele) semBater = 0;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((e, golpe) -> {
            if (e == ele) venceram();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            ele = null;
            lugar = null;
            falta = PRIMEIRO;
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            if (ele != null) sumir(false);
        });
        // Sobra de uma queda do servidor.
        ServerEntityEvents.ENTITY_LOAD.register((e, mundo) -> {
            if (e.entityTags().contains(MARCA) && e != ele || e.entityTags().contains(LACAIO) && ele == null) mundo.getServer().execute(e::discard);
        });
    }

    private static Tipo sorteado() {
        return Tipo.values()[SORTE.nextInt(Tipo.values().length)];
    }

    /** /boss spawn: poe um na frente do op, sem esperar a hora. */
    private static int testar(CommandContext<CommandSourceStack> c, Tipo t) throws CommandSyntaxException {
        ServerPlayer j = c.getSource().getPlayerOrException();
        if (ele != null) sumir(false);
        nascer(j.level(), chao(j.level(), j.getBlockX() + 12, j.getBlockZ()), IntegerArgumentType.getInteger(c, "level"), t);
        return 1;
    }

    private static int onde(CommandSourceStack c) {
        if (ele == null) c.sendSuccess(() -> Component.translatable("titulos.chefe_nenhum"), false);
        else c.sendSuccess(() -> Component.translatable("titulos.chefe_onde", titulo(), "" + ele.getBlockX(), "" + ele.getBlockZ()), false);
        return 1;
    }

    /** "Boss level 3: Phantom Spider". O painel le este comeco no log para avisar no Discord. */
    private static MutableComponent titulo() {
        return Component.translatable("titulos.chefe_titulo", "" + nivel, tipo.nome());
    }

    private static void dizer(MinecraftServer s, String chave, ChatFormatting cor, Object... partes) {
        s.getPlayerList().broadcastSystemMessage(Component.translatable(chave, partes).withStyle(cor), false);
    }

    // ---- nascer e sumir

    static void tique(MinecraftServer s) {
        if (ele != null) {
            ele.resetFallDistance();      // sem dano de queda, e sem pisotear plantacao
            if (s.getTickCount() % 20 == 0) segundo();
            return;
        }
        if (s.getTickCount() % 20 != 0 || s.overworld().players().isEmpty()) return;
        ServerLevel m = s.overworld();
        if (falta > 0) {
            falta--;
        } else if (lugar == null) {
            procurar(m);      // um lugar por segundo, para nao travar o jogo
        } else {
            segurar(m, lugar);
            if (!m.isPositionEntityTicking(lugar) || !m.areEntitiesLoaded(ChunkPos.pack(lugar))) return;
            int sorte = SORTE.nextInt(100), n = 0;
            while (sorte >= SORTEIO[n]) sorte -= SORTEIO[n++];
            nascer(m, lugar, n + 1, sorteado());
        }
    }

    private static void procurar(ServerLevel m) {
        List<ServerPlayer> todos = m.players();
        ServerPlayer j = todos.get(SORTE.nextInt(todos.size()));
        BlockPos spawn = m.getRespawnData().pos();
        double volta = SORTE.nextDouble() * Math.PI * 2, longe = PERTO_DE_ALGUEM + SORTE.nextInt(ATE - PERTO_DE_ALGUEM);
        int x = (int) (j.getX() + Math.cos(volta) * longe), z = (int) (j.getZ() + Math.sin(volta) * longe);
        double doSpawn = Math.hypot(x - spawn.getX(), z - spawn.getZ());
        if (doSpawn > RAIO_DO_MAPA || doSpawn < LONGE_DO_SPAWN) return;
        for (ServerPlayer o : m.getServer().getPlayerList().getPlayers()) {
            if (o.level() == m && Math.hypot(o.getX() - x, o.getZ() - z) < ACORDA + 50) return;
            var cama = o.getRespawnConfig();
            if (cama != null && Math.hypot(cama.respawnData().pos().getX() - x, cama.respawnData().pos().getZ() - z) < LONGE_DE_CASA) return;
        }
        BlockPos p = chao(m, x, z);
        if (m.getChunkAt(p).getInhabitedTime() > TERRENO_USADO) return;
        if (!m.getBlockState(p.below()).isFaceSturdy(m, p.below(), Direction.UP) || !m.getFluidState(p).isEmpty()) return;
        lugar = p;
        segurar(m, p);
    }

    /** Mantem aquele pedaco do mapa funcionando sem ninguem por perto. O proprio jogo solta 15 segundos depois. */
    private static void segurar(ServerLevel m, BlockPos p) {
        m.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(p), 3);
    }

    private static BlockPos chao(ServerLevel m, int x, int z) {
        m.getChunk(x >> 4, z >> 4);
        return m.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
    }

    private static void nascer(ServerLevel m, BlockPos p, int n, Tipo t) {
        nivel = n;
        tipo = t;
        Mob b = tipo.bicho.create(m, EntitySpawnReason.EVENT);
        if (b == null) return;
        b.addTag(MARCA);
        b.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        b.setPersistenceRequired();
        b.setCanPickUpLoot(false);
        b.setNoAi(true);
        b.setGlowingTag(true);
        int i = n - 1;
        base(b, Attributes.MAX_HEALTH, VIDA[i]);
        base(b, Attributes.ATTACK_DAMAGE, DANO[i]);
        base(b, Attributes.ARMOR, ARMADURA[i]);
        base(b, Attributes.ARMOR_TOUGHNESS, n * 2);
        base(b, Attributes.SCALE, tipo == Tipo.PHANTOM_SPIDER ? 1 + (TAMANHO[i] - 1) * 0.6 : TAMANHO[i]);
        base(b, Attributes.MOVEMENT_SPEED, VELOCIDADE[i] * (tipo == Tipo.ROTTEN_KING ? 1.25 : 1));
        base(b, Attributes.KNOCKBACK_RESISTANCE, 0.2 * n);
        base(b, Attributes.FOLLOW_RANGE, 64);
        base(b, Attributes.STEP_HEIGHT, 1.1);
        b.setHealth(b.getMaxHealth());
        if (tipo != Tipo.PHANTOM_SPIDER) {
            // O capacete tambem evita que pegue fogo de dia.
            vestir(b, EquipmentSlot.HEAD, n < 3 ? Items.IRON_HELMET : n < 5 ? Items.DIAMOND_HELMET : Items.NETHERITE_HELMET);
            vestir(b, EquipmentSlot.MAINHAND, switch (tipo) {
                case STORM_ARCHER -> Items.BOW;
                case EXECUTIONER -> Items.NETHERITE_SWORD;
                case WARLORD -> Items.NETHERITE_AXE;
                default -> Items.AIR;
            });
        }
        b.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 0, true, false));
        b.setCustomName(titulo().withStyle(ChatFormatting.DARK_RED));
        ele = b;
        acordado = false;
        sozinho = luta = semBater = 0;
        raio = null;
        barra = new ServerBossEvent(UUID.randomUUID(), titulo(), BossBarColor.RED, BossBarOverlay.NOTCHED_10);
        m.addFreshEntity(b);
        dizer(m.getServer(), "titulos.chefe_nasceu", ChatFormatting.GOLD, titulo(), "" + p.getX(), "" + p.getZ(), "" + ESPERA / 60);
        for (ServerPlayer j : m.getServer().getPlayerList().getPlayers()) {
            j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6f, 0.8f);
        }
    }

    private static void base(Mob b, Holder<Attribute> qual, double quanto) {
        AttributeInstance a = b.getAttribute(qual);
        if (a != null) a.setBaseValue(quanto);
    }

    private static void vestir(Mob b, EquipmentSlot onde, Item qual) {
        ItemStack i = new ItemStack(qual);
        if (!i.isEmpty()) {
            i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
            // A forca vem so do nivel, nao da arma na mao.
            if (onde == EquipmentSlot.MAINHAND) i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        }
        b.setItemSlot(onde, i);
        b.setDropChance(onde, 0);
    }

    private static void acabou() {
        ServerLevel m = (ServerLevel) ele.level();
        barra.removeAllPlayers();
        for (Entity e : m.getEntities((Entity) null, ele.getBoundingBox().inflate(160), x -> x.entityTags().contains(LACAIO))) e.discard();
        ele = null;
        lugar = null;
        falta = INTERVALO;
    }

    private static void sumir(boolean avisar) {
        Mob b = ele;
        MutableComponent nome = titulo();
        MinecraftServer s = b.level().getServer();
        acabou();
        Dano.merecem(b);
        b.discard();
        if (avisar) dizer(s, "titulos.chefe_sumiu", ChatFormatting.GRAY, nome);
    }

    private static void venceram() {
        Mob b = ele;
        MutableComponent nome = titulo();
        MinecraftServer s = b.level().getServer();
        int n = nivel;
        Tipo t = tipo;
        acabou();
        List<String> nicks = new ArrayList<>();
        for (UUID id : Dano.merecem(b)) {
            Ficha.de(id).desafios += n;
            Recompensas.sortear(s, id, t, n);
            Ficha.mudou();
            ServerPlayer j = s.getPlayerList().getPlayer(id);
            if (j == null) continue;
            nicks.add(j.getScoreboardName());
            j.giveExperiencePoints(XP[n - 1]);
        }
        Ficha.gravar();
        if (nicks.isEmpty()) dizer(s, "titulos.chefe_morreu", ChatFormatting.GRAY, nome);
        else dizer(s, "titulos.chefe_vencido", ChatFormatting.GREEN, nome, String.join(", ", nicks));
    }

    // ---- luta

    private static List<ServerPlayer> perto(double blocos) {
        List<ServerPlayer> p = new ArrayList<>();
        for (ServerPlayer j : ((ServerLevel) ele.level()).players()) {
            if (j.isAlive() && !j.isSpectator() && Math.hypot(j.getX() - ele.getX(), j.getZ() - ele.getZ()) <= blocos) p.add(j);
        }
        return p;
    }

    private static void acordar() {
        acordado = true;
        ele.setNoAi(false);
        ServerLevel m = (ServerLevel) ele.level();
        m.playSound(null, ele.getX(), ele.getY(), ele.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 4, 1.2f);
        for (ServerPlayer j : perto(ACORDA)) j.sendSystemMessage(Component.translatable("titulos.chefe_acordou", titulo()).withStyle(ChatFormatting.RED));
    }

    private static void segundo() {
        if (ele.isRemoved()) {
            sumir(true);
            return;
        }
        ServerLevel m = (ServerLevel) ele.level();
        segurar(m, ele.blockPosition());
        List<ServerPlayer> perto = perto(ACORDA);
        sozinho = perto.isEmpty() ? sozinho + 1 : 0;
        if (sozinho >= ESPERA) {
            sumir(true);
            return;
        }
        if (!acordado) {
            if (perto.isEmpty()) return;
            acordar();
        }
        barra.setProgress(Math.max(0, ele.getHealth() / ele.getMaxHealth()));
        for (ServerPlayer j : List.copyOf(barra.getPlayers())) if (!perto.contains(j)) barra.removePlayer(j);
        for (ServerPlayer j : perto) barra.addPlayer(j);

        ServerPlayer alvo = null;
        for (ServerPlayer j : perto) {
            if (!j.isCreative() && (alvo == null || j.distanceToSqr(ele) < alvo.distanceToSqr(ele))) alvo = j;
        }
        if (alvo == null) return;
        luta++;
        semBater++;
        ele.setTarget(alvo);
        double longe = alvo.distanceTo(ele);
        // Vem atras de quem esta longe, e alcanca quem subiu num pilar ou se fechou num buraco.
        if (longe > 40 ? luta % 3 == 0 : ele.isInWater() || semBater >= 10 && tipo != Tipo.STORM_ARCHER) {
            pular(longe > 40 ? ele.position().add(alvo.position().subtract(ele.position()).normalize().scale(32)) : alvo.position(), longe > 40 ? 2 : 3);
            semBater = 0;
        }
        if (longe > 40) return;
        boolean fraco = ele.getHealth() < ele.getMaxHealth() * 0.3f;
        int pressa = fraco && nivel >= 4 ? 1 : 0;      // nos niveis altos, fica mais agressivo no fim
        switch (tipo) {
            case ROTTEN_KING -> {
                if (luta % (7 - nivel / 2 - pressa) == 0 && longe > 4) saltar(alvo);
                if (nivel >= 3 && luta % 20 == 0) chamar(EntityTypes.ZOMBIE, nivel - 1);
            }
            case STORM_ARCHER -> {
                if (luta % (4 - pressa) == 0 && ele.hasLineOfSight(alvo)) flechas(alvo, nivel < 3 ? 3 : nivel * 2 - 1);
                if (nivel >= 3 && longe < 6 && luta % 6 == 0) pular(alvo.position(), 14);
            }
            case PHANTOM_SPIDER -> {
                if (luta % (8 - nivel - pressa) == 0) {
                    Vec3 costas = alvo.position().subtract(alvo.getLookAngle().multiply(1, 0, 1).normalize().scale(2.5));
                    pular(costas, 1);
                    if (alvo.distanceTo(ele) < 5) efeito(alvo, nivel >= 5 ? MobEffects.BLINDNESS : MobEffects.POISON, 3 + nivel, 0);
                }
                if (nivel >= 3 && luta % 20 == 0) chamar(EntityTypes.CAVE_SPIDER, nivel - 1);
            }
            case EXECUTIONER -> {
                if (nivel >= 4 && luta % 8 == 6 && longe > 5) {
                    puxar(alvo);
                } else if (luta % (8 - pressa * 2) == 0) {
                    girar(4 + nivel * 0.5);
                }
            }
            case WARLORD -> {
                if (raio != null) cair();
                else if (luta % (7 - nivel / 2 - pressa) == 0) raio = alvo.position();
                if (raio != null) m.sendParticles(ParticleTypes.ELECTRIC_SPARK, raio.x, raio.y + 0.2, raio.z, 60, 1.2, 0.1, 1.2, 0.05);
                if (luta % 6 == 3 && longe > 5) saltar(alvo);
            }
        }
    }

    private static double dano() {
        return DANO[nivel - 1];
    }

    private static void efeito(ServerPlayer j, Holder<MobEffect> qual, int segundos, int forca) {
        j.addEffect(new MobEffectInstance(qual, segundos * 20, forca), ele);
    }

    private static void saltar(ServerPlayer alvo) {
        Vec3 d = alvo.position().subtract(ele.position());
        double h = Math.max(1, d.horizontalDistance()), forca = Math.min(1.9, 0.35 + h * 0.11);
        ele.setDeltaMovement(d.x / h * forca, 0.45, d.z / h * forca);
        ele.needsSync = true;
        ((ServerLevel) ele.level()).playSound(null, ele.getX(), ele.getY(), ele.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1, 1.3f);
    }

    /** Aparece perto de um ponto, num lugar onde cabe. Nao mexe em nenhum bloco. */
    private static void pular(Vec3 onde, double raio) {
        ServerLevel m = (ServerLevel) ele.level();
        for (int t = 0; t < 24; t++) {
            double volta = SORTE.nextDouble() * Math.PI * 2;
            double x = onde.x + Math.cos(volta) * raio, z = onde.z + Math.sin(volta) * raio;
            if (!m.hasChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4)) continue;
            for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, 5, -5, 8, -8, 12, -12}) {
                BlockPos p = BlockPos.containing(x, onde.y + dy, z);
                if (m.getBlockState(p.below()).getCollisionShape(m, p.below()).isEmpty() || !m.getFluidState(p).isEmpty()) continue;
                if (!m.noCollision(ele, ele.getBoundingBox().move(x - ele.getX(), p.getY() + 0.05 - ele.getY(), z - ele.getZ()))) continue;
                m.sendParticles(ParticleTypes.PORTAL, ele.getX(), ele.getY() + 1, ele.getZ(), 40, 0.5, 1, 0.5, 0.3);
                ele.teleportTo(x, p.getY() + 0.05, z);
                m.sendParticles(ParticleTypes.PORTAL, x, p.getY() + 1, z, 40, 0.5, 1, 0.5, 0.3);
                m.playSound(null, x, p.getY(), z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1, 0.8f);
                return;
            }
        }
    }

    private static void chamar(EntityType<? extends Mob> qual, int quantos) {
        ServerLevel m = (ServerLevel) ele.level();
        int vivos = m.getEntities((Entity) null, ele.getBoundingBox().inflate(48), e -> e.entityTags().contains(LACAIO)).size();
        for (int i = vivos; i < quantos; i++) {
            Mob b = qual.create(m, EntitySpawnReason.EVENT);
            if (b == null) return;
            b.addTag(LACAIO);
            b.snapTo(ele.getX() + SORTE.nextDouble() * 2 - 1, ele.getY() + 0.1, ele.getZ() + SORTE.nextDouble() * 2 - 1);
            b.setCanPickUpLoot(false);
            m.addFreshEntity(b);
            b.setTarget(ele.getTarget());
        }
    }

    /** Um leque de flechas, uma ao lado da outra. */
    private static void flechas(ServerPlayer alvo, int quantas) {
        ServerLevel m = (ServerLevel) ele.level();
        Vec3 d = alvo.getEyePosition().subtract(0, 0.4, 0).subtract(ele.getEyePosition());
        double plano = d.horizontalDistance();
        for (int i = 0; i < quantas; i++) {
            double lado = Math.toRadians((i - (quantas - 1) / 2.0) * 7);
            Arrow a = new Arrow(m, ele, new ItemStack(Items.ARROW), ele.getMainHandItem());
            a.pickup = AbstractArrow.Pickup.DISALLOWED;
            a.shoot(d.x * Math.cos(lado) - d.z * Math.sin(lado), d.y + plano * 0.12, d.x * Math.sin(lado) + d.z * Math.cos(lado), 2.2f, 1);
            a.setBaseDamage(dano() / 4);
            if (nivel >= 3) a.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, nivel >= 5 ? 1 : 0));
            m.addFreshEntity(a);
        }
        m.playSound(null, ele.getX(), ele.getY(), ele.getZ(), SoundEvents.SKELETON_SHOOT, SoundSource.HOSTILE, 1, 0.7f);
    }

    /** Golpe em volta, com empurrao. Da para escapar se afastando. */
    private static void girar(double raio) {
        ServerLevel m = (ServerLevel) ele.level();
        for (int i = 0; i < 40; i++) {
            double v = Math.PI * 2 * i / 40;
            m.sendParticles(ParticleTypes.SWEEP_ATTACK, ele.getX() + Math.cos(v) * raio * 0.8, ele.getY() + 1, ele.getZ() + Math.sin(v) * raio * 0.8, 1, 0, 0, 0, 0);
        }
        m.playSound(null, ele.getX(), ele.getY(), ele.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 2, 0.5f);
        for (ServerPlayer j : perto(raio)) {
            if (Math.abs(j.getY() - ele.getY()) > 4) continue;
            j.hurtServer(m, m.damageSources().mobAttack(ele), (float) dano());
            efeito(j, MobEffects.WITHER, 2 + nivel, 0);
            empurrar(j, 1.2, 0.4);
        }
    }

    private static void puxar(ServerPlayer j) {
        empurrar(j, -Math.min(2, j.distanceTo(ele) * 0.16), 0.35);
        ServerLevel m = (ServerLevel) ele.level();
        m.playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.TRIDENT_RIPTIDE_1.value(), SoundSource.HOSTILE, 1, 0.7f);
    }

    private static void empurrar(ServerPlayer j, double forca, double alto) {
        Vec3 d = j.position().subtract(ele.position()).multiply(1, 0, 1).normalize();
        j.push(d.x * forca, alto, d.z * forca);
        j.connection.send(new ClientboundSetEntityMotionPacket(j));
    }

    /** O raio e so visual, para nao botar fogo em nada. O dano e nosso, com um segundo de aviso no chao. */
    private static void cair() {
        ServerLevel m = (ServerLevel) ele.level();
        LightningBolt l = EntityTypes.LIGHTNING_BOLT.create(m, EntitySpawnReason.EVENT);
        if (l != null) {
            l.setVisualOnly(true);
            l.snapTo(raio);
            m.addFreshEntity(l);
        }
        for (ServerPlayer j : m.players()) {
            if (j.isAlive() && j.position().distanceTo(raio) <= 2.5) j.hurtServer(m, m.damageSources().mobAttack(ele), (float) (dano() * 1.3));
        }
        raio = null;
    }
}

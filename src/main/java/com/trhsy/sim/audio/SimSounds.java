package com.trhsy.sim.audio;

import net.minecraft.World;

/**
 * 模拟城市音效名表（逐项对齐原版 1.12.2 {@code loader/SoundRegistry.java} 的 145 个注册名）。
 *
 * <p>MITE 1.6.4 无 Forge {@code SoundEvent} 注册表：音效直接放在
 * {@code assets/minecraft/sounds/<name>.ogg}，由 {@code SoundsRegisterEvent#register(String)}
 * 注册进 {@code SoundPool}，播放走 {@code World#playSoundEffect}。
 * 原版 145 个 ogg 已全部从 {@code simulated.jar} 搬运，文件名与此处常量值（小写）一致。
 * 注：原版 {@code FSPEAKU} 注册了但 jar 内无 {@code fspeaku.ogg}，故 {@link #ALL} 跳过该条，
 * 与 {@code fspeaki.ogg} 未注册一样，均保持与原版一致。</p>
 */
public final class SimSounds {

    private SimSounds() {
    }

    public static final String BAKERF = "bakerf";
    public static final String BAKERM = "bakerm";
    public static final String BEAMDOWN = "beamdown";
    public static final String BEAMDOWNTWO = "beamdowntwo";
    public static final String BEAMF = "beamf";
    public static final String BEAMM = "beamm";
    public static final String BIRTH = "birth";
    public static final String BLARGA = "blarga";
    public static final String BLARGB = "blargb";
    public static final String BLARGC = "blargc";
    public static final String BLARGD = "blargd";
    public static final String BLARGE = "blarge";
    public static final String BLARGF = "blargf";
    public static final String BLARGG = "blargg";
    public static final String BLARGH = "blargh";
    public static final String BLARGI = "blargi";
    public static final String BLARGJ = "blargj";
    public static final String BLARGK = "blargk";
    public static final String BLARGL = "blargl";
    public static final String BLARGM = "blargm";
    public static final String BLARGN = "blargn";
    public static final String BLARGO = "blargo";
    public static final String BLARGP = "blargp";
    public static final String BLARGQ = "blargq";
    public static final String BLARGR = "blargr";
    public static final String BLARGS = "blargs";
    public static final String BLARGT = "blargt";
    public static final String BLARGU = "blargu";
    public static final String BLARGV = "blargv";
    public static final String BLARGW = "blargw";
    public static final String BLARGX = "blargx";
    public static final String BLARGY = "blargy";
    public static final String BLARGZ = "blargz";
    public static final String BURGERFA = "burgerfa";
    public static final String BURGERFB = "burgerfb";
    public static final String BURGERFC = "burgerfc";
    public static final String BURGERFD = "burgerfd";
    public static final String BURGERFE = "burgerfe";
    public static final String BURGERFF = "burgerff";
    public static final String BURGERMA = "burgerma";
    public static final String BURGERMB = "burgermb";
    public static final String BURGERMC = "burgermc";
    public static final String BURGERMD = "burgermd";
    public static final String BURGERME = "burgerme";
    public static final String BURGERMF = "burgermf";
    public static final String CASH = "cash";
    public static final String CASHSHORT = "cashshort";
    public static final String CHEESEMACHINE = "cheesemachine";
    public static final String COMPUTER = "computer";
    public static final String CONSTRUCTION = "construction";
    public static final String SIM_U_BUILDING_CONSTRUCTOR_ACTIVATED = "sim_u_building_constructor_activated";
    public static final String SIM_U_KRAFT_DDD_MINING_CONSTRUCTOR_ACTIVATED = "sim_u_kraft_ddd_mining_constructor_activated";
    public static final String SIM_U_DDD = "sim_u_ddd";
    public static final String SIM_U_KRAFT_DDD_FARMING_CONSTRUCTOR_ACTIVATED = "sim_u_kraft_ddd_farming_constructor_activated";
    public static final String COUGHF = "coughf";
    public static final String COUGHM = "coughm";
    public static final String CSPEAKA = "cspeaka";
    public static final String CSPEAKB = "cspeakb";
    public static final String CSPEAKC = "cspeakc";
    public static final String DAYFONE = "dayfone";
    public static final String DAYFTHREE = "dayfthree";
    public static final String DAYFTWO = "dayftwo";
    public static final String DAYMONE = "daymone";
    public static final String DAYMTHREE = "daymthree";
    public static final String DAYMTWO = "daymtwo";
    public static final String FEIGHT = "feight";
    public static final String FNINE = "fnine";
    public static final String FONE = "fone";
    public static final String FSEVEN = "fseven";
    public static final String FSPEAKA = "fspeaka";
    public static final String FSPEAKB = "fspeakb";
    public static final String FSPEAKC = "fspeakc";
    public static final String FSPEAKD = "fspeakd";
    public static final String FSPEAKE = "fspeake";
    public static final String FSPEAKF = "fspeakf";
    public static final String FSPEAKG = "fspeakg";
    public static final String FSPEAKH = "fspeakh";
    public static final String FSPEAKU = "fspeaku";
    public static final String FSPEAKJ = "fspeakj";
    public static final String FSPEAKK = "fspeakk";
    public static final String FSPEAKL = "fspeakl";
    public static final String FSPEAKM = "fspeakm";
    public static final String FSPEAKN = "fspeakn";
    public static final String FSPEAKO = "fspeako";
    public static final String FSPEAKP = "fspeakp";
    public static final String FSPEAKQ = "fspeakq";
    public static final String FSPEAKR = "fspeakr";
    public static final String FSPEAKS = "fspeaks";
    public static final String FTHREE = "fthree";
    public static final String FTWO = "ftwo";
    public static final String FWXBAD = "fwxbad";
    public static final String HELLOF = "hellof";
    public static final String HELLOC = "helloc";
    public static final String HELLOM = "hellom";
    public static final String LAUGHF = "laughf";
    public static final String LAUGHM = "laughm";
    public static final String LIGHTONE = "lightone";
    public static final String MEIGHT = "meight";
    public static final String MERCHM = "merchm";
    public static final String MFIVE = "mfive";
    public static final String MFOUR = "mfour";
    public static final String MNINE = "mnine";
    public static final String MONE = "mone";
    public static final String MSEVEN = "mseven";
    public static final String MSIX = "msix";
    public static final String MSPEAKA = "mspeaka";
    public static final String MSPEAKB = "mspeakb";
    public static final String MSPEAKC = "mspeakc";
    public static final String MSPEAKD = "mspeakd";
    public static final String MSPEAKE = "mspeake";
    public static final String MSPEAKF = "mspeakf";
    public static final String MSPEAKG = "mspeakg";
    public static final String MSPEAKH = "mspeakh";
    public static final String MSPEAKI = "mspeaki";
    public static final String MSPEAKJ = "mspeakj";
    public static final String MSPEAKK = "mspeakk";
    public static final String MSPEAKL = "mspeakl";
    public static final String MSPEAKM = "mspeakm";
    public static final String MSPEAKN = "mspeakn";
    public static final String MSPEAKO = "mspeako";
    public static final String MSPEAKP = "mspeakp";
    public static final String MSPEAKQ = "mspeakq";
    public static final String MSPEAKR = "mspeakr";
    public static final String MSPEAKS = "mspeaks";
    public static final String MTHREE = "mthree";
    public static final String MTWO = "mtwo";
    public static final String MWXBAD = "mwxbad";
    public static final String NIGHTFONE = "nightfone";
    public static final String NIGHTFTHREE = "nightfthree";
    public static final String NIGHTFTWO = "nightftwo";
    public static final String NIGHTMONE = "nightmone";
    public static final String NIGHTMTHREE = "nightmthree";
    public static final String NIGHTMTWO = "nightmtwo";
    public static final String OUCHF = "ouchf";
    public static final String OUCHM = "ouchm";
    public static final String POWER_DOWN = "power_down";
    public static final String PREGNANT = "pregnant";
    public static final String IM_READ_Y = "im_read_y";
    public static final String IM_READ_M = "im_read_m";
    public static final String ROOSTER = "rooster";
    public static final String SHEARS = "shears";
    public static final String SNEEZEF = "sneezef";
    public static final String SNEEZEM = "sneezem";
    public static final String WELCOME = "welcome";
    public static final String WINDMILL = "windmill";

    /** 实际有 ogg 资源的注册名（供 {@code SimEvent.onSoundsRegister} 逐个注册）。 */
    public static final String[] ALL = {
            BAKERF, BAKERM, BEAMDOWN, BEAMDOWNTWO, BEAMF, BEAMM,
            BIRTH, BLARGA, BLARGB, BLARGC, BLARGD, BLARGE,
            BLARGF, BLARGG, BLARGH, BLARGI, BLARGJ, BLARGK,
            BLARGL, BLARGM, BLARGN, BLARGO, BLARGP, BLARGQ,
            BLARGR, BLARGS, BLARGT, BLARGU, BLARGV, BLARGW,
            BLARGX, BLARGY, BLARGZ, BURGERFA, BURGERFB, BURGERFC,
            BURGERFD, BURGERFE, BURGERFF, BURGERMA, BURGERMB, BURGERMC,
            BURGERMD, BURGERME, BURGERMF, CASH, CASHSHORT, CHEESEMACHINE,
            COMPUTER, CONSTRUCTION, SIM_U_BUILDING_CONSTRUCTOR_ACTIVATED, SIM_U_KRAFT_DDD_MINING_CONSTRUCTOR_ACTIVATED, SIM_U_DDD, SIM_U_KRAFT_DDD_FARMING_CONSTRUCTOR_ACTIVATED,
            COUGHF, COUGHM, CSPEAKA, CSPEAKB, CSPEAKC, DAYFONE,
            DAYFTHREE, DAYFTWO, DAYMONE, DAYMTHREE, DAYMTWO, FEIGHT,
            FNINE, FONE, FSEVEN, FSPEAKA, FSPEAKB, FSPEAKC,
            FSPEAKD, FSPEAKE, FSPEAKF, FSPEAKG, FSPEAKH, FSPEAKJ,
            FSPEAKK, FSPEAKL, FSPEAKM, FSPEAKN, FSPEAKO, FSPEAKP,
            FSPEAKQ, FSPEAKR, FSPEAKS, FTHREE, FTWO, FWXBAD,
            HELLOF, HELLOC, HELLOM, LAUGHF, LAUGHM, LIGHTONE,
            MEIGHT, MERCHM, MFIVE, MFOUR, MNINE, MONE,
            MSEVEN, MSIX, MSPEAKA, MSPEAKB, MSPEAKC, MSPEAKD,
            MSPEAKE, MSPEAKF, MSPEAKG, MSPEAKH, MSPEAKI, MSPEAKJ,
            MSPEAKK, MSPEAKL, MSPEAKM, MSPEAKN, MSPEAKO, MSPEAKP,
            MSPEAKQ, MSPEAKR, MSPEAKS, MTHREE, MTWO, MWXBAD,
            NIGHTFONE, NIGHTFTHREE, NIGHTFTWO, NIGHTMONE, NIGHTMTHREE, NIGHTMTWO,
            OUCHF, OUCHM, POWER_DOWN, PREGNANT, IM_READ_Y, IM_READ_M,
            ROOSTER, SHEARS, SNEEZEF, SNEEZEM, WELCOME, WINDMILL
    };

    /** 服务端可在任意位置调用：客户端由 SoundManager 解析音效名，服务端为安全空操作。 */
    public static void play(World world, double x, double y, double z, String name, float volume, float pitch) {
        if (world == null || name == null || name.isEmpty()) {
            return;
        }
        try {
            world.playSoundEffect(x, y, z, name, volume, pitch);
        } catch (Throwable ignored) {
            // 客户端未注册该音效 / 专用服无 SoundManager 时静默跳过
        }
    }
}

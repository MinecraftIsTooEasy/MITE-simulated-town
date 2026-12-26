package com.trhsy.sim.network.packets;

import com.trhsy.sim.client.gui.GuiFolk;
import com.trhsy.sim.npc.NpcData;
import com.trhsy.sim.npc.SimRace;
import com.trhsy.sim.npc.SimRelationship;
import com.trhsy.sim.npc.SimTrait;
import com.trhsy.sim.network.SimNetwork;
import moddedmite.rustedironcore.network.Packet;
import moddedmite.rustedironcore.network.PacketByteBuf;
import net.minecraft.EntityPlayer;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;

/**
 * S2C：让客户端打开市民信息界面（对齐原版 {@code PacketOpenFolkGui}）。
 *
 * <p>携带展示所需的全部字段，含种族名与三项特质名称/描述（原版
 * {@code folkRaceName}、{@code folkTrait1/2/3}、{@code folkTraitDesc1/2/3}）；
 * 其余字段逐项对齐原版。</p>
 */
public class S2COpenFolkGui implements Packet {

    private String uuid;
    private String name;
    private int age;
    private String raceName;
    private int gender;
    private String jobTitle;
    private String housingStatus;
    private String relationshipStatus;
    private String status;
    private String hungerStatus;
    private String relationshipData;
    private float skillBuilding;
    private float skillFarming;
    private float skillMining;
    private String trait1;
    private String trait2;
    private String trait3;
    private String traitDesc1;
    private String traitDesc2;
    private String traitDesc3;
    private float pregnancyStage;

    public S2COpenFolkGui() {
    }

    public S2COpenFolkGui(String uuid, String name, int age, String raceName, int gender,
                          String jobTitle, String housingStatus, String relationshipStatus,
                          String status, String hungerStatus, String relationshipData,
                          float skillBuilding, float skillFarming, float skillMining,
                          String trait1, String trait2, String trait3,
                          String traitDesc1, String traitDesc2, String traitDesc3,
                          float pregnancyStage) {
        this.uuid = uuid;
        this.name = name;
        this.age = age;
        this.raceName = raceName;
        this.gender = gender;
        this.jobTitle = jobTitle;
        this.housingStatus = housingStatus;
        this.relationshipStatus = relationshipStatus;
        this.status = status;
        this.hungerStatus = hungerStatus;
        this.relationshipData = relationshipData;
        this.skillBuilding = skillBuilding;
        this.skillFarming = skillFarming;
        this.skillMining = skillMining;
        this.trait1 = trait1;
        this.trait2 = trait2;
        this.trait3 = trait3;
        this.traitDesc1 = traitDesc1;
        this.traitDesc2 = traitDesc2;
        this.traitDesc3 = traitDesc3;
        this.pregnancyStage = pregnancyStage;
    }

    public S2COpenFolkGui(PacketByteBuf buf) {
        this.uuid = buf.readString();
        this.name = buf.readString();
        this.age = buf.readInt();
        this.raceName = buf.readString();
        this.gender = buf.readInt();
        this.jobTitle = buf.readString();
        this.housingStatus = buf.readString();
        this.relationshipStatus = buf.readString();
        this.status = buf.readString();
        this.hungerStatus = buf.readString();
        this.relationshipData = buf.readString();
        this.skillBuilding = buf.readFloat();
        this.skillFarming = buf.readFloat();
        this.skillMining = buf.readFloat();
        this.trait1 = buf.readString();
        this.trait2 = buf.readString();
        this.trait3 = buf.readString();
        this.traitDesc1 = buf.readString();
        this.traitDesc2 = buf.readString();
        this.traitDesc3 = buf.readString();
        this.pregnancyStage = buf.readFloat();
    }

    @Override
    public void write(PacketByteBuf buf) {
        buf.writeString(this.uuid == null ? "" : this.uuid);
        buf.writeString(this.name == null ? "" : this.name);
        buf.writeInt(this.age);
        buf.writeString(this.raceName == null ? "" : this.raceName);
        buf.writeInt(this.gender);
        buf.writeString(this.jobTitle == null ? "" : this.jobTitle);
        buf.writeString(this.housingStatus == null ? "" : this.housingStatus);
        buf.writeString(this.relationshipStatus == null ? "" : this.relationshipStatus);
        buf.writeString(this.status == null ? "" : this.status);
        buf.writeString(this.hungerStatus == null ? "" : this.hungerStatus);
        buf.writeString(this.relationshipData == null ? "" : this.relationshipData);
        buf.writeFloat(this.skillBuilding);
        buf.writeFloat(this.skillFarming);
        buf.writeFloat(this.skillMining);
        buf.writeString(this.trait1 == null ? "" : this.trait1);
        buf.writeString(this.trait2 == null ? "" : this.trait2);
        buf.writeString(this.trait3 == null ? "" : this.trait3);
        buf.writeString(this.traitDesc1 == null ? "" : this.traitDesc1);
        buf.writeString(this.traitDesc2 == null ? "" : this.traitDesc2);
        buf.writeString(this.traitDesc3 == null ? "" : this.traitDesc3);
        buf.writeFloat(this.pregnancyStage);
    }

    @Override
    public void apply(EntityPlayer player) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiFolk(this));
    }

    @Override
    public ResourceLocation getChannel() {
        return SimNetwork.FOLK_DATA;
    }

    // ---- GUI 读取用的 getter ----
    public String uuid() { return this.uuid; }
    public String name() { return this.name; }
    public int age() { return this.age; }
    public String raceName() { return this.raceName; }
    public int gender() { return this.gender; }
    public String jobTitle() { return this.jobTitle; }
    public String housingStatus() { return this.housingStatus; }
    public String relationshipStatus() { return this.relationshipStatus; }
    public String status() { return this.status; }
    public String hungerStatus() { return this.hungerStatus; }
    public String relationshipData() { return this.relationshipData; }
    public float skillBuilding() { return this.skillBuilding; }
    public float skillFarming() { return this.skillFarming; }
    public float skillMining() { return this.skillMining; }
    public String trait1() { return this.trait1; }
    public String trait2() { return this.trait2; }
    public String trait3() { return this.trait3; }
    public String traitDesc1() { return this.traitDesc1; }
    public String traitDesc2() { return this.traitDesc2; }
    public String traitDesc3() { return this.traitDesc3; }
    public float pregnancyStage() { return this.pregnancyStage; }

    /** 服务端工厂：从权威 NpcData 组装展示数据（对齐原版 PacketOpenFolkGui 构造）。 */
    public static S2COpenFolkGui create(NpcData data) {
        if (data == null) {
            return null;
        }
        // 关系列表：原版逐条 FolkRelationship.getText() = "对方名:称呼"，分号分隔
        StringBuilder rel = new StringBuilder();
        int i = 0;
        for (SimRelationship r : data.getRelationships()) {
            String text = r.displayText();
            if (text == null || text.isEmpty()) {
                continue;
            }
            if (i > 0) {
                rel.append(';');
            }
            rel.append(text);
            i++;
        }
        String hunger = data.getHungerText() + ":[" + fmt(data.getHunger()) + "]";
        SimRace race = data.getRace();
        java.util.List<SimTrait> traits = data.getTraits();
        SimTrait t1 = traits.size() > 0 ? traits.get(0) : null;
        SimTrait t2 = traits.size() > 1 ? traits.get(1) : null;
        SimTrait t3 = traits.size() > 2 ? traits.get(2) : null;
        return new S2COpenFolkGui(
                data.getId() == null ? "" : data.getId().toString(),
                data.getFullName(), data.getAge(),
                race == null ? SimRace.HUMAN.raceName : race.raceName,
                data.getGender(),
                data.getJobTitle(), data.getHousingStatus(), data.getRelationshipStatus(),
                data.getStatusText(), hunger, rel.toString(),
                data.getSkillBuilding(), data.getSkillFarming(), data.getSkillMining(),
                t1 == null ? "" : t1.traitName,
                t2 == null ? "" : t2.traitName,
                t3 == null ? "" : t3.traitName,
                t1 == null ? "" : t1.traitDesc,
                t2 == null ? "" : t2.traitDesc,
                t3 == null ? "" : t3.traitDesc,
                data.getPregnancyStage());
    }

    private static String fmt(double v) {
        return String.format("%.1f", v);
    }
}

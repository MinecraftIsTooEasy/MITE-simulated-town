package com.trhsy.sim.npc;

import java.util.Random;

/**
 * 市民姓名表。<b>数据全部照抄原版 sim 1.12.2 的 lang 资源</b>，一字未改：
 * <ul>
 *   <li>英文表来自 {@code en_us.lang} 的 {@code container.sim.MaleNames / FemaleNames / LastNames}</li>
 *   <li>中文表来自 {@code zh_cn.lang} 的同名键（百家姓 + 双字/三字名）</li>
 * </ul>
 *
 * <p>原版就是这么做的：名字表放在 lang 里按语言给默认值，再由配置项允许玩家覆盖
 * （见原版 {@code ConfigLoader.configMaleNames / configFemaleNames / configSurnames}）。
 * 我们保留了同样的"中/英双表 + 配置切换"结构，只把开关接到 {@code SimConfig}。</p>
 *
 * <p>另外原版还有两条规则也一并保留：</p>
 * <ul>
 *   <li>名按<b>性别</b>取（{@code gender} 0=男 1=女）；</li>
 *   <li>全名顺序<b>跟随语言</b>：英文「名 姓」，中文「姓 名」（见 {@link #fullName}）。</li>
 * </ul>
 *
 * <p><b>本文件的数组由工具从原版 lang 生成，请勿手改</b>；要改名字表请改源 lang，
 * 或以后加"玩家自定义姓名表"配置项。</p>
 */
public final class NpcNames {

    private NpcNames() {
    }

    /** 英文男性名（165 个）。 */
    public static final String[] EN_MALE = {
        "Aaron", "Adam", "Alan", "Albatrude", "Alexander", "Amaranth", "Andrew", "Angelo", "Baldric", "Bartholomew", "Basher", "Beau", "Ben", "Benie", "Bennie", "Bill", "Blaize", "Bob", "Boots", "Brad", "Bradley", "Breaker", "Brian", "Bruce", "Butler", "Cable", "Caeser", "Carlos", "Carrington", "Cassius", "Clarence", "CrazyDave", "Dan", "Darren", "Darth", "David", "Derek", "Dorian", "Dougal", "Drake", "Drakkar", "Draven", "Earl", "Ed", "Edward", "Fane", "Fark", "Fernando", "Frank", "Frankie", "Fred", "Gabe", "Gary", "Ged", "Gerry", "Glynne", "Godfrey", "Grendel", "Grunter", "Happy", "Harry", "Hercules", "Horatio", "Howard", "Ike", "Isaac", "Jack", "James", "Jay", "Jean-Luc", "Jens", "Jeremy", "Jerry", "Jessie", "Jesus", "Jim", "Jimmy", "Joe", "John", "Jose", "Jose", "Joseph", "Juan", "Justin", "Justin", "Kellam", "Ken", "Kevin", "Knuckles", "Lars", "Lazarus", "Lewis", "Loki", "Lorenzo", "Louis", "Lumpy", "Lynk", "Malcolm", "Markus", "Martin", "Maximus", "Michael", "Mozart", "Noire", "Norman", "Notch", "Obsidian", "Olaf", "Oswaldo", "Oxnard", "Ozzy", "Perkin", "Pete", "Philip", "Pumpkin", "Ralph", "Randy", "Red", "Reks", "Rick", "Rogue", "Romeo", "Roy", "Samuel", "Schmitty", "Scott", "Sean", "Seifer", "Seth", "Seymour", "Sheldon", "Sid", "Simon", "Slash", "Spud", "Steele", "Stephen", "Steve", "Steven", "Storm", "Stryker", "Tazer", "Thunder", "Tidus", "Todd", "Tom", "Uther", "Valen", "Vance", "Velderveer", "Victor", "Virion", "Wayne", "Wendle", "William", "Willie", "Wolfgang", "Wyatt", "Xensor", "Yoda", "Zac", "Zander", "Zelroth", "Zero", "Zorro",
    };

    /** 英文女性名（186 个）。 */
    public static final String[] EN_FEMALE = {
        "Adele", "Agnes", "Alice", "Alouette", "Amelia", "Angela", "Anne", "Annette", "Annie", "Anthuria", "Audrey", "Belladonna", "Bellinda", "Beryl", "Betty", "BigDoris", "Blossom", "Bluebell", "Breezy", "Bridget", "Bubbles", "Bunty", "Chalice", "Charlotte", "Chibi", "ChiChi", "Chlodeswinthe", "Cinnamon", "Coco", "Connie", "Cosette", "Cressida", "Cynthia", "Daphne", "Dimpleblossom", "Dimples", "Druscilla", "Elizabeth", "Elphina", "Ermengarde", "Essence", "Fe Fe", "Finola", "Floris", "Foofi", "Forsythia", "Foxglove", "Francesca", "Freesia", "Frida", "Funnysplash", "Gardenia", "Georgette", "Giggles", "Gladys", "Glimmer", "Gossamer", "Gwendoline", "Hannah", "Harriet", "Hayley", "Hazel", "Heidi", "Helga", "Hilary", "Himiltrud", "Honor", "Honoria", "Hortensia", "Hyacinth", "Imeena", "Iris", "Jane", "Janet", "Joanne", "Juliet", "Kali", "Karen", "Kate", "Kathy", "Katrina", "Kay", "Kerry", "Kristy", "Lavinia", "Leeta", "LiloLil", "Lisa", "Lizette", "Lobelia", "Louise", "Lucretia", "Lumiona", "Luna", "Lurleen", "Lyndis", "Lynette", "Macey", "Madonna", "Maggie", "Maple", "Marie", "Marilee", "Martha", "Mary", "Maude", "Maureen", "Maxine", "Maya", "Michelle", "Mikki", "Mildred", "Millie", "Minnie", "Morningpuff", "Morticia", "Myrtle", "Mystery", "Neen", "Nicolette", "Nightshade", "Nina", "Ninja", "Odette", "Olive", "Pansy", "Pansy", "Paprika", "Patricia", "Peachy", "Pearl", "Persephone", "Phoebe", "Pinky", "Plumeria", "Poppy", "Posy", "Primrose", "Priscilla", "Queenie", "Quintessa", "Rebbeca", "Rhonda", "Ronni", "Rosa", "Rosette", "Ruby", "Scarlet", "Schmarina", "Semolina", "Serena", "Severa", "Sharron", "Sheila", "Subrina", "Sunflower", "Susan", "Susie", "Suzette", "Suzie", "Talula", "Tamara", "Tammie", "Tansy", "Tera", "Tessa", "Tiffaney", "Tourmaline", "Trina", "Trinity", "Trish", "Trudi", "Truffles", "Tulipdance", "Twinkleboots", "Ukara", "Ursula", "Velocity", "Velvet", "Vervain", "Violet", "Violet", "Wilma", "Winterwillow", "Xyla", "Yvette",
    };

    /** 英文姓（157 个）。 */
    public static final String[] EN_LAST = {
        "Acorn", "Aferditie", "Alebuckle", "AnchorArms", "Anvilbrow", "Arsette", "Arsing", "Astley", "Bacon", "Bailey", "Beiber", "Bijoux", "Bilberry", "Binkydiggle", "Bitterpool", "Blonk", "Blueberry", "Booth", "Boothby", "Boozewob", "Brandybuck", "Brocx", "Bugger", "Bumbletoad", "Bumfondle", "Bunce", "Buntflog", "Button", "Butts", "Claus", "Clinton", "Clutz", "Cox", "Creaper", "Cupid", "Curlynoggin", "Dalek", "Dapplewink", "Dent", "Derp", "Derpy", "Diaper", "Diggle", "Dimfury", "Dimplegourd", "Dimplehorn", "Donglefart", "Dover", "Dugbloron", "Dulek", "Dumbledug", "Eaglefeathers", "Easyrider", "Featherbottom", "Featheroak", "Firsty", "Fitzwilliam", "Flashheart", "Flickersand", "Flintrock", "Freckles", "Fumblemore", "Garlicfeet", "Gawkroger", "Giggerty", "Glitterbreath", "Goodbody", "Gravy", "Grayblade", "Griffin", "Griswold", "Grubb", "Handy", "Hather", "Havealot", "Head", "Hogpen", "Hunt", "Jabberwocky", "Jaffa", "Jibberjabba", "Jigglybop", "Jingles", "Jones", "Kegbuster", "Kettle", "Kitchen", "Kneebiter", "LaForce", "Laforge", "Lister", "Loordes", "MacArse", "Maplebutton", "Marblemantle", "Mayflower", "McBucket", "McBurp", "McCoy", "McDonald", "McFries", "McNugget", "Merry", "Moist", "Moneypenny", "Mucus", "Mugwort", "Nabaztag", "Neon", "Nibbles", "Oaktoes", "O'Brian", "O'Leary", "O'Mygod", "O'Notch", "O'Reily", "Pebble", "Peculier", "Persson", "Picard", "Plank", "Plop", "Plumdrop", "Plunder", "Plunder", "Potter", "Power", "Reed", "Riker", "Rumble", "Shadespyre", "Shakespeare", "Sherman", "Silverwood", "Smith", "Snot", "Sparklebutter", "Spitznoggle", "Steelfinger", "Strider", "Stumbletoe", "Tate", "Testificate", "Thornburrow", "Twinklefig", "Twistybees", "Underwood", "Vader", "Walsch", "Windywings", "Winterbottom", "Wonker", "Yenocheq", "Yog", "Zaragamba", "Flooberwag", "Norsepapper",
    };

    /** 中文男性名（99 个）。 */
    public static final String[] ZH_MALE = {
        "泽林", "沛荣", "嘉浩", "睿哲", "志源", "昀然", "知新", "熙贤", "于海", "锦凯", "梓航", "俊栋", "祺宇", "宇杰", "展鹏", "智渊", "宇辰", "浩栋", "博然", "俊杰", "浩志", "泽怀", "正清", "怀德", "怀德", "杰凡", "天祺", "天宇", "俊成", "轩宇", "泽宇", "振华", "千志", "祥麟", "锦荣", "禹东", "浩然", "锐泽", "向荣", "博明", "博胜", "俊瀚", "骏年", "康胜", "希杰", "嘉荣", "学海", "玉泽", "宏义", "荣昕", "辰皓", "依瑞", "梓勇", "骏喆", "俊英", "和正", "锐意", "泽宇", "俊德", "宏博", "俊誉", "昊然", "正志", "杰文", "锦伦", "瑞谦", "宏峻", "博然", "悦鑫", "昌宇", "靖宇", "茂琪", "佳俊", "锦骏", "景凯", "昊文", "子鸣", "智宇", "恒毅", "齐卓", "润文", "德浩", "靖翰", "俊凯", "文栋", "浩熙", "元俊", "玮润", "嘉宇", "嘉豪", "喆依", "辰哲", "柳林", "星海", "祥熠", "盛铭", "鹏志", "润浩", "锐翰",
    };

    /** 中文女性名（192 个）。 */
    public static final String[] ZH_FEMALE = {
        "霏怡", "雅诗", "凝如", "筠枫", "蕴齐", "媛楚", "小妙", "芯融", "萱春", "阳雪", "馨静", "凝湘", "凝云", "香怡", "宜涵", "雅奇", "柔婉", "梦媛", "夏雅", "菡芝", "流蕾", "仪梦", "丽愫", "韶丹", "映婕", "芷尔", "澜烟", "宇秋", "心曼", "云慧", "欢妍", "慧晴", "惠筱", "欣凡", "菱曦", "湘涵", "曼铭", "佩惠", "语琪", "倚家", "听洛", "怡紫", "凌曦", "恨萍", "彤娜", "元莲", "含风", "凝羽", "谷凝", "飘纯", "悠舒", "松秋", "婉梓", "琳伶", "悦雪", "婧颖", "宣芳", "瑾彤", "采馨", "柔雅", "艺淳", "清思", "嫣英", "柚如", "芷熙", "芸萱", "筱萱", "雪洛", "筱璐", "琳静", "贞文", "彤新", "湘美", "晨欣", "语莲", "敏思", "玲慧", "颍丝", "宛伊", "然希", "桑涵", "如瑞", "丽琀", "宛艺", "阳云", "佩卿", "妙熙", "曼铃", "歆希", "欣楚", "愫媛", "慧琳", "梅彦", "笑敏", "云璐", "颖春", "馨娴", "忆平", "婷锦", "雅玮", "贞妍", "怡语", "熙嘉", "然梅", "子初", "嘉熙", "语晓", "佳元", "瞳姝", "儿嘉", "宁旻", "瑛傲", "蔓梦", "欣缘", "镟寒", "轩香", "雪怡", "惠涵", "青赫", "颖一", "苇雁", "惜婷", "思慧", "沛永", "文南", "慧嘉", "佳畅", "云悦", "郗欣", "熙祎", "铭敏", "艺蔓", "梦泽", "铭素", "和巧", "琦惠", "燕佑", "曦娇", "夏馨", "初嘉", "聪汶", "倪芯", "聆玉", "媚彤", "一雯", "玥忆", "菁雅", "雅小", "婉慧", "绮雨", "倪怀", "岚海", "婵曦", "园涵", "莺昕", "懿梦", "岚琳", "尚天", "颖子", "欣冰", "琳瑷", "靖曼", "博筠", "琪怡", "秀俊", "意岚", "薇曼", "珍寄", "侨伊", "雁语", "媛瑜", "雨淑", "骞纱", "菱莺", "檀珍", "漫维", "彤蕾", "倩真", "祺朵", "旻敏", "雨琳", "菡雁", "欣娟", "碧莉", "畅曦", "瑾泉", "梅熹", "钰翠", "平怡", "娅丹", "丽愫", "晓岚",
    };

    /** 中文姓（百家姓）（494 个）。 */
    public static final String[] ZH_LAST = {
        "赵", "钱", "孙", "李", "周", "吴", "郑", "王", "冯", "陈", "褚", "卫", "蒋", "沈", "韩", "杨", "朱", "秦", "尤", "许", "何", "吕", "施", "张", "孔", "曹", "严", "华", "金", "魏", "陶", "姜", "戚", "谢", "邹", "喻", "柏", "水", "窦", "章", "云", "苏", "潘", "葛", "奚", "范", "彭", "郎", "鲁", "韦", "昌", "马", "苗", "凤", "花", "方", "俞", "任", "袁", "柳", "酆", "鲍", "史", "唐", "费", "廉", "岑", "薛", "雷", "贺", "倪", "汤", "滕", "殷", "罗", "毕", "郝", "邬", "安", "常", "乐", "于", "时", "傅", "皮", "卞", "齐", "康", "伍", "余", "元", "卜", "顾", "孟", "平", "黄", "和", "穆", "萧", "尹", "姚", "邵", "湛", "汪", "祁", "毛", "禹", "狄", "米", "贝", "明", "臧", "计", "伏", "成", "戴", "谈", "宋", "茅", "庞", "熊", "纪", "舒", "屈", "项", "祝", "董", "梁", "杜", "阮", "蓝", "闵", "席", "季", "麻", "强", "贾", "路", "娄", "危", "江", "童", "颜", "郭", "梅", "盛", "林", "刁", "钟", "徐", "邱", "骆", "高", "夏", "蔡", "田", "樊", "胡", "凌", "霍", "虞", "万", "支", "柯", "昝", "管", "卢", "莫", "经", "房", "裘", "缪", "干", "解", "应", "宗", "丁", "宣", "贲", "邓", "郁", "单", "杭", "洪", "包", "诸", "左", "石", "崔", "吉", "钮", "龚", "程", "嵇", "邢", "滑", "裴", "陆", "荣", "翁", "荀", "羊", "於", "惠", "甄", "曲", "家", "封", "芮", "羿", "储", "靳", "汲", "邴", "糜", "松", "井", "段", "富", "巫", "乌", "焦", "巴", "弓", "牧", "隗", "山", "谷", "车", "侯", "宓", "蓬", "全", "郗", "班", "仰", "秋", "仲", "伊", "宫", "宁", "仇", "栾", "暴", "甘", "钭", "厉", "戎", "祖", "武", "符", "刘", "景", "詹", "束", "龙", "叶幸", "司", "韶", "郜", "黎", "蓟", "薄", "印", "宿", "白", "怀", "蒲", "邰", "从", "鄂", "索", "咸", "籍", "赖", "卓", "蔺", "屠", "蒙", "池", "乔", "阴", "鬱", "胥", "能", "苍", "双", "闻", "莘", "党", "翟", "谭", "贡", "劳", "逄", "姬", "申", "扶", "堵", "冉", "宰", "郦", "雍", "郤", "璩", "桑", "桂", "濮", "牛", "寿", "通", "边", "扈", "燕", "冀", "郏", "浦", "尚", "农", "温", "别", "庄", "晏", "柴", "瞿", "阎", "充", "慕", "连", "茹", "习", "宦", "艾", "鱼", "容", "向", "古", "易", "慎", "戈", "廖", "庾", "终", "暨", "居", "衡", "步", "都", "耿", "满", "弘", "匡", "国", "文", "寇", "广", "禄", "阙", "东", "欧", "殳", "沃", "利", "蔚", "越", "夔", "隆", "师", "巩", "厍", "聂", "晁勾", "敖", "融", "冷", "訾", "辛", "阚", "那", "简", "饶", "空", "曾", "毋", "沙", "乜", "养", "鞠", "须", "丰", "巢", "关", "蒯", "相", "查", "后", "荆", "红", "游竺", "权逯", "盖益", "桓公", "司马", "上官", "欧阳", "夏侯", "诸葛", "闻人", "东方", "赫连", "皇甫", "尉迟", "公羊", "澹台", "公冶", "宗政", "濮阳", "淳于", "单于", "太叔", "申屠", "公孙", "仲孙", "轩辕", "令狐", "钟离", "宇文", "长孙", "慕容", "鲜于", "闾丘", "司徒", "司空", "丌官", "司寇", "仉督", "子车", "颛孙", "端木", "巫马", "公西", "漆雕", "乐正", "壤驷", "公良", "拓跋", "夹谷", "宰父", "谷梁", "晋", "楚", "闫", "法", "汝", "鄢", "涂", "钦", "段干", "百里", "东郭", "南门", "呼延", "归", "海", "羊舌", "微生", "岳", "帅", "缑", "亢", "况郈", "有琴", "梁丘", "左丘", "东门", "西门", "商", "牟", "佘", "佴", "伯", "赏", "南宫", "墨", "哈", "谯", "笪", "年", "爱", "阳", "佟", "第五", "言", "福",
    };

    // ------------------------------------------------------------ 取值

    /** 按性别与语言取一个名。{@code gender}：0=男 1=女；优先用服务端同步的自定义姓名表。 */
    public static String forename(int gender, boolean english, Random random) {
        String[] custom = gender == 1
                ? com.trhsy.sim.config.SimConfig.serverFemaleNames()
                : com.trhsy.sim.config.SimConfig.serverMaleNames();
        if (custom != null && custom.length > 0) {
            return pick(custom, random);
        }
        String[] pool = english
                ? (gender == 1 ? EN_FEMALE : EN_MALE)
                : (gender == 1 ? ZH_FEMALE : ZH_MALE);
        return pick(pool, random);
    }

    /** 按语言取一个姓；优先用服务端同步的自定义姓氏表。 */
    public static String surname(boolean english, Random random) {
        String[] custom = com.trhsy.sim.config.SimConfig.serverSurnames();
        if (custom != null && custom.length > 0) {
            return pick(custom, random);
        }
        return pick(english ? EN_LAST : ZH_LAST, random);
    }

    private static String pick(String[] pool, Random random) {
        if (pool == null || pool.length == 0) {
            return "";
        }
        return pool[random.nextInt(pool.length)];
    }

    /**
     * 按风格组合全名。{@code english == true} → 「名 姓」；否则「姓 名」
     * （与原版 {@code NpcData.getName()} 一致：{@code en_US} 名在前，其它语言姓在前）。
     */
    public static String fullName(String forename, String surname, boolean english) {
        String f = forename == null ? "" : forename.trim();
        String s = surname == null ? "" : surname.trim();
        return (english ? f + " " + s : s + " " + f).trim();
    }
}

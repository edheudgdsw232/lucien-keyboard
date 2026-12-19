package com.lucien.keyboard

/**
 * Offline 26-key Pinyin phrase lexicon.
 *
 * This first phrase-aware release intentionally keeps the dictionary bundled
 * and local. It handles common conversational phrases as a single candidate;
 * a full Rime/librime engine integration remains a separate native build task.
 */
object PinyinEngine {
    private val entries = listOf(
        "a|啊","ai|爱","an|安","ba|把","baba|爸爸","baobei|宝贝","bai|白","ban|办","bang|帮","bao|包",
        "bei|被","ben|本","bi|比","bian|变","bie|别","bing|并","bu|不",
        "cai|才","can|参","cao|操","ce|测","cha|查","chang|常","chao|超","che|车","cheng|成","chi|吃","chong|重","chu|出","chuan|传","chun|春","ci|次","cong|从","cuo|错",
        "da|大","dai|带","dan|但","dao|到","de|的","deng|等","di|地","dian|点","dong|动","dou|都","du|读",
        "e|饿","er|而",
        "fa|发","faguo|法国","fayu|法语","fan|反","fang|方","fei|非","fen|分","feng|风","fu|服",
        "ga|嘎","gai|该","gan|干","gao|高","ge|个","gen|跟","gong|工","gou|够","guo|国",
        "ha|哈","hai|还","han|汉","hao|好","he|和","hei|黑","hen|很","hou|后","hua|话","huan|换","hui|会","huo|活",
        "ji|几","jia|家","jian|见","jiang|讲","jiao|教","jiaoxue|教学","jiaoshi|教师","jie|接","jin|今","jing|经","jiu|就","ju|举",
        "ka|卡","kai|开","kan|看","ke|可","ken|肯","kong|空","kuai|快","ku|苦",
        "la|啦","lai|来","lan|蓝","lao|老","le|了","lei|类","li|里","lian|连","liang|两","liao|聊","lie|列","lin|林","ling|灵","liu|六","long|龙","lou|楼","lu|路","lun|论","luo|罗",
        "ma|吗","mai|买","man|慢","mang|忙","mao|毛","mei|没","men|们","mi|米","mian|面","ming|明","mo|莫","mu|母",
        "na|那","nai|奶","nan|南","nang|囊","nao|脑","ne|呢","nei|内","neng|能","ni|你","nian|年","nihao|你好","nin|您","ning|宁","niu|牛","nong|农","nu|努","nv|女",
        "o|哦","ou|欧",
        "pa|怕","pai|排","pan|盘","pang|旁","pao|跑","pei|陪","peng|朋","pi|批","pian|片","piao|票","pin|品","ping|平","po|破","pu|普",
        "qi|起","qian|前","qiang|强","qie|切","qin|亲","qing|请","qiu|求","qu|去","quan|全","que|却","qun|群",
        "ran|然","rang|让","re|热","ren|人","ri|日","rong|容","ru|如","ruan|软","rui|瑞","run|润","ruo|若",
        "sa|撒","sai|赛","san|三","sang|桑","sao|扫","se|色","sen|森","sha|啥","shang|上","shao|少","she|社","shen|什","sheng|生","shi|是","shou|手","shu|书","shui|水","shuo|说","si|四","song|送","su|苏","suan|算","sui|岁","sun|孙","suo|所",
        "ta|他","tai|太","tan|谈","tang|堂","tao|套","te|特","teng|疼","ti|提","tian|天","tiao|条","ting|听","tong|同","tou|头","tu|图","tuan|团","tui|推","tun|吞","tuo|拖",
        "wa|哇","wai|外","wan|完","wang|王","wei|为","wen|问","wo|我","wode|我的","women|我们","wu|无",
        "xi|西","xi|喜","xi|洗","xi|系","xia|下","xian|先","xiang|想","xiao|小","xie|谢","xin|新","xing|行","xiong|熊","xiu|修","xu|需","xue|学","xuexi|学习","xuan|选",
        "ya|呀","yan|言","yang|样","yao|要","ye|也","yi|一","yin|因","ying|应","yong|用","you|有","yu|于","yuan|元","yue|月","yun|云",
        "za|杂","zai|在","zan|咱","zao|早","ze|则","zei|贼","zen|怎","zeng|增","zha|查","zhai|摘","zhan|站","zhang|张","zhao|找","zhe|这","zhen|真","zheng|正","zhi|知","zhong|中","zhou|周","zhu|主","zhuan|转","zhuang|装","zhui|追","zhun|准","zhuo|桌","zi|字","zong|总","zou|走","zu|组","zuo|做"
    ).mapNotNull {
        val parts = it.split("|", limit = 2)
        if (parts.size == 2) parts[0] to parts[1] else null
    }

    // Frequent whole-word/whole-phrase candidates for continuous Pinyin typing.
    private val phrases = listOf(
        "xihuanni" to "喜欢你",
        "xihuanwo" to "喜欢我",
        "xihuanta" to "喜欢他",
        "xihuan" to "喜欢",
        "woaini" to "我爱你",
        "woaizhongguo" to "我爱中国",
        "woxiangni" to "我想你",
        "woxiangyao" to "我想要",
        "woxiang" to "我想",
        "woxiangwen" to "我想问",
        "wode" to "我的",
        "wodemen" to "我们的",
        "women" to "我们",
        "nimen" to "你们",
        "nimenhao" to "你们好",
        "nihao" to "你好",
        "zaijian" to "再见",
        "zaoan" to "早安",
        "zaoshanghao" to "早上好",
        "wanshanghao" to "晚上好",
        "xiawuhao" to "下午好",
        "xiexie" to "谢谢",
        "xiexieni" to "谢谢你",
        "duibuqi" to "对不起",
        "meiguanxi" to "没关系",
        "qingwen" to "请问",
        "keyi" to "可以",
        "bukeyi" to "不可以",
        "wojuede" to "我觉得",
        "wobuzhidao" to "我不知道",
        "zhidao" to "知道",
        "buzhidao" to "不知道",
        "jintian" to "今天",
        "mingtian" to "明天",
        "zuotian" to "昨天",
        "xianzai" to "现在",
        "dengyixia" to "等一下",
        "zenmeyang" to "怎么样",
        "weishenme" to "为什么",
        "yinwe i".replace(" ", "") to "因为",
        "suoy i".replace(" ", "") to "所以",
        "shihou" to "时候",
        "shijian" to "时间",
        "gongzuo" to "工作",
        "shenghuo" to "生活",
        "xuexi" to "学习",
        "xuesheng" to "学生",
        "jiaoshi" to "教师",
        "jiaoxue" to "教学",
        "shangke" to "上课",
        "xiake" to "下课",
        "yingyu" to "英语",
        "zhongwen" to "中文",
        "fayu" to "法语",
        "faguo" to "法国",
        "zhongguo" to "中国",
        "touluz" to "图卢兹",
        "nanchang" to "南昌",
        "pengyou" to "朋友",
        "haopengyou" to "好朋友",
        "henha o".replace(" ", "") to "很好",
        "feichang" to "非常",
        "yidian" to "一点",
        "duoshao" to "多少",
        "zhege" to "这个",
        "nage" to "那个",
        "shenme" to "什么",
        "nali" to "哪里",
        "xianzai" to "现在",
        "jiayou" to "加油"
    )

    fun suggest(input: String, limit: Int = 6): List<String> {
        val p = input.lowercase().filter { it in 'a'..'z' }
        if (p.isEmpty()) return emptyList()

        val phraseMatches = phrases
            .filter { it.first.startsWith(p) }
            .sortedWith(compareByDescending<Pair<String, String>> { it.first == p }
                .thenBy { it.first.length })
            .map { it.second }

        val syllableMatches = entries
            .filter { it.first.startsWith(p) }
            .sortedWith(compareByDescending<Pair<String, String>> { it.first == p }
                .thenBy { it.second.length })
            .map { it.second }

        return (phraseMatches + syllableMatches).distinct().take(limit)
    }
}

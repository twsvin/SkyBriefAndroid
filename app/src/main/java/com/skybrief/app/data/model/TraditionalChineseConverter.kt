package com.skybrief.app.data.model

import android.os.Build

/**
 * Converts Simplified Chinese geographic/city names to Traditional Chinese (zh-Hant).
 * Layer 1: Common regional place-name phrases.
 * Layer 2: Android ICU Transliterator ("Simplified-Traditional") on API 29+ (covers full Unicode CJK).
 * Layer 3: Pure-Kotlin unambiguous S->T fallback map for API 26-28 and JVM unit tests.
 */
object TraditionalChineseConverter {

    private val icuTransliterator: Any? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.icu.text.Transliterator.getInstance("Simplified-Traditional")
            } else {
                null
            }
        }.getOrNull()
    }

    // Specific place-name & regional phrasing overrides applied before character conversion
    private val phraseOverrides: List<Pair<String, String>> = listOf(
        "赫尔辛基" to "赫爾辛基",
        "奥斯陆" to "奧斯陸",
        "苏黎世" to "蘇黎世",
        "乌鲁木齐" to "烏魯木齊",
        "哈尔滨" to "哈爾濱",
        "斯瓦尔巴群岛" to "斯瓦爾巴群島",
        "雷克雅未克" to "雷克雅維克",
        "哥本哈根" to "哥本哈根",
        "斯德哥尔摩" to "斯德哥爾摩",
        "阿姆斯特丹" to "阿姆斯特丹",
        "布鲁塞尔" to "布魯塞爾",
        "维也纳" to "維也納",
        "法兰克福" to "法蘭克福",
        "慕尼黑" to "慕尼黑",
        "马德里" to "馬德里",
        "巴塞罗那" to "巴塞隆拿",
        "里斯本" to "里斯本",
        "圣彼得堡" to "聖彼得堡",
        "莫斯科" to "莫斯科",
        "伊斯坦布尔" to "伊斯坦堡",
        "华盛顿" to "華盛頓",
        "旧金山" to "舊金山",
        "洛杉矶" to "洛杉磯",
        "西雅图" to "西雅圖",
        "温哥华" to "溫哥華",
        "多伦多" to "多倫多",
        "蒙特利尔" to "滿地可",
        "墨尔本" to "墨爾本",
        "奥克兰" to "奧克蘭",
        "惠灵顿" to "威靈頓",
        "首尔" to "首爾",
        "冲绳" to "沖繩",
        "福冈" to "福岡",
        "广岛" to "廣島",
        "长崎" to "長崎",
        "胡志明市" to "胡志明市",
        "吉隆坡" to "吉隆坡",
        "槟城" to "檳城",
        "印度尼西亚" to "印尼",
        "马来西亚" to "馬來西亞",
        "菲律宾" to "菲律賓",
        "澳大利亚" to "澳洲",
        "新西兰" to "新西蘭",
        "俄罗斯" to "俄羅斯",
        "乌克兰" to "烏克蘭",
        "捷克共和国" to "捷克",
        "中国香港" to "中國香港",
        "香港特别行政区" to "香港特別行政區",
        "澳门特别行政区" to "澳門特別行政區",
        "台湾" to "台灣",
        "台北" to "台北",
        "台中" to "台中",
        "台南" to "台南",
        "台东" to "台東",
    )

    // Unambiguous Simplified -> Traditional characters for geography/city names (API 26-28 & JVM fallback)
    private val charFallbackMap: Map<Char, Char> = mapOf(
        '亚' to '亞', '亿' to '億', '伦' to '倫', '伟' to '偉', '传' to '傳', '伪' to '偽',
        '体' to '體', '余' to '餘', '佛' to '佛', '保' to '保', '俄' to '俄', '克' to '克',
        '兰' to '蘭', '兴' to '興', '关' to '關', '军' to '軍', '农' to '農', '冲' to '沖',
        '决' to '決', '净' to '淨', '凉' to '涼', '凌' to '凌', '凤' to '鳳', '凯' to '凱',
        '刘' to '劉', '刚' to '剛', '创' to '創', '划' to '劃', '剑' to '劍', '务' to '務',
        '动' to '動', '励' to '勵', '劳' to '勞', '势' to '勢', '勋' to '勳', '化' to '化',
        '区' to '區', '医' to '醫', '华' to '華', '协' to '協', '单' to '單', '卖' to '賣',
        '卢' to '盧', '卫' to '衛', '厂' to '廠', '历' to '歷', '压' to '壓', '厦' to '廈',
        '县' to '縣', '参' to '參', '双' to '雙', '发' to '發', '变' to '變', '叙' to '敘',
        '台' to '台', '叶' to '葉', '号' to '號', '叹' to '嘆', '听' to '聽', '启' to '啟',
        '吴' to '吳', '员' to '員', '周' to '周', '响' to '響', '团' to '團', '园' to '園',
        '围' to '圍', '图' to '圖', '国' to '國', '圣' to '聖', '场' to '場', '块' to '塊',
        '坚' to '堅', '坛' to '壇', '坝' to '壩', '坞' to '塢', '坟' to '墳', '坠' to '墜',
        '垒' to '壘', '垦' to '墾', '垫' to '墊', '壮' to '壯', '声' to '聲', '壳' to '殼',
        '壶' to '壺', '处' to '處', '备' to '備', '复' to '復', '头' to '頭', '夸' to '誇',
        '夺' to '奪', '奋' to '奮', '奖' to '獎', '奥' to '奧', '妆' to '妝', '妇' to '婦',
        '妈' to '媽', '娄' to '婁', '威' to '威', '娇' to '嬌', '娜' to '娜', '孙' to '孫',
        '学' to '學', '宁' to '寧', '宝' to '寶', '实' to '實', '宠' to '寵', '审' to '審',
        '宪' to '憲', '宫' to '宮', '宽' to '寬', '宾' to '賓', '对' to '對', '寻' to '尋',
        '导' to '導', '寿' to '壽', '将' to '將', '尔' to '爾', '尘' to '塵', '尧' to '堯',
        '尽' to '盡', '层' to '層', '属' to '屬', '冈' to '岡', '岛' to '島', '岩' to '岩',
        '岭' to '嶺', '岳' to '岳', '岸' to '岸', '峡' to '峽', '峰' to '峰', '崇' to '崇',
        '屿' to '嶼', '岁' to '歲', '岂' to '豈', '岗' to '崗', '岚' to '嵐', '巅' to '巔',
        '币' to '幣', '帅' to '帥', '师' to '師', '帐' to '帳', '帘' to '簾', '带' to '帶',
        '帮' to '幫', '干' to '干', '广' to '廣', '庄' to '莊', '庆' to '慶', '庐' to '廬',
        '库' to '庫', '应' to '應', '庙' to '廟', '庞' to '龐', '废' to '廢', '开' to '開',
        '异' to '異', '弃' to '棄', '张' to '張', '弥' to '彌', '弯' to '彎', '弹' to '彈',
        '强' to '強', '归' to '歸', '当' to '當', '录' to '錄', '彦' to '彥', '彩' to '彩',
        '彻' to '徹', '征' to '征', '径' to '徑', '御' to '御', '德' to '德', '忆' to '憶',
        '忧' to '憂', '怀' to '懷', '态' to '態', '总' to '總', '恋' to '戀', '恒' to '恆',
        '恩' to '恩', '悦' to '悅', '悬' to '懸', '惠' to '惠', '爱' to '愛', '宪' to '憲',
        '战' to '戰', '户' to '戶', '扑' to '撲', '扩' to '擴', '扫' to '掃', '扬' to '揚',
        '抚' to '撫', '抛' to '拋', '护' to '護', '报' to '報', '担' to '擔', '拉' to '拉',
        '拥' to '擁', '择' to '擇', '据' to '據', '损' to '損', '换' to '換', '捷' to '捷',
        '掌' to '掌', '摄' to '攝', '摆' to '擺', '摇' to '搖', '摊' to '攤', '攒' to '攢',
        '敌' to '敵', '数' to '數', '斋' to '齋', '斯' to '斯', '新' to '新', '断' to '斷',
        '无' to '無', '旧' to '舊', '时' to '時', '旷' to '曠', '明' to '明', '春' to '春',
        '显' to '顯', '晋' to '晉', '晓' to '曉', '晕' to '暈', '晖' to '暉', '暂' to '暫',
        '畅' to '暢', '书' to '書', '会' to '會', '月' to '月', '朗' to '朗', '东' to '東',
        '机' to '機', '杀' to '殺', '杂' to '雜', '权' to '權', '条' to '條', '来' to '來',
        '杨' to '楊', '杰' to '傑', '松' to '松', '极' to '極', '构' to '構', '枢' to '樞',
        '枣' to '棗', '枫' to '楓', '枪' to '槍', '柏' to '柏', '荣' to '榮', '标' to '標',
        '栈' to '棧', '栋' to '棟', '栏' to '欄', '树' to '樹', '栖' to '棲', '样' to '樣',
        '桥' to '橋', '桦' to '樺', '桨' to '槳', '桩' to '樁', '梦' to '夢', '检' to '檢',
        '棉' to '棉', '棚' to '棚', '棕' to '棕', '森' to '森', '棱' to '稜', '楼' to '樓',
        '榆' to '榆', '榄' to '欖', '槟' to '檳', '樱' to '櫻', '欢' to '歡', '欧' to '歐',
        '步' to '步', '岁' to '歲', '历' to '歷', '归' to '歸', '歼' to '殲', '残' to '殘',
        '壳' to '殼', '毕' to '畢', '毡' to '氈', '气' to '氣', '氢' to '氫', '氧' to '氧',
        '水' to '水', '永' to '永', '汉' to '漢', '汗' to '汗', '江' to '江', '池' to '池',
        '汤' to '湯', '汪' to '汪', '汰' to '汰', '汲' to '汲', '决' to '決', '汽' to '汽',
        '沃' to '沃', '沈' to '瀋', '沉' to '沉', '沙' to '沙', '沟' to '溝', '没' to '沒',
        '沧' to '滄', '沪' to '滬', '河' to '河', '油' to '油', '治' to '治', '沼' to '沼',
        '泉' to '泉', '法' to '法', '波' to '波', '泽' to '澤', '泾' to '涇', '洁' to '潔',
        '洋' to '洋', '洒' to '灑', '洛' to '洛', '洞' to '洞', '津' to '津', '洪' to '洪',
        '洲' to '洲', '活' to '活', '洼' to '窪', '洽' to '洽', '派' to '派', '流' to '流',
        '浅' to '淺', '浆' to '漿', '济' to '濟', '浏' to '瀏', '浑' to '渾', '浓' to '濃',
        '浙' to '浙', '浦' to '浦', '浩' to '浩', '浪' to '浪', '海' to '海', '涂' to '塗',
        '消' to '消', '涌' to '湧', '涛' to '濤', '涝' to '澇', '涟' to '漣', '涡' to '渦',
        '涣' to '渙', '涤' to '滌', '润' to '潤', '涧' to '澗', '涨' to '漲', '淮' to '淮',
        '深' to '深', '渊' to '淵', '清' to '清', '渔' to '漁', '渐' to '漸', '渝' to '渝',
        '渠' to '渠', '渡' to '渡', '渤' to '渤', '温' to '溫', '渭' to '渭', '港' to '港',
        '游' to '游', '湖' to '湖', '湘' to '湘', '湛' to '湛', '湾' to '灣', '湿' to '濕',
        '源' to '源', '溪' to '溪', '滨' to '濱', '滩' to '灘', '满' to '滿', '漓' to '漓',
        '演' to '演', '漠' to '漠', '漫' to '漫', '潍' to '濰', '潜' to '潛', '潮' to '潮',
        '潭' to '潭', '澄' to '澄', '澎' to '澎', '澳' to '澳', '澜' to '瀾', '瀑' to '瀑',
        '灯' to '燈', '灵' to '靈', '灿' to '燦', '炉' to '爐', '炎' to '炎', '烟' to '煙',
        '热' to '熱', '焕' to '煥', '焦' to '焦', '照' to '照', '熊' to '熊', '燕' to '燕',
        '爱' to '愛', '爷' to '爺', '尔' to '爾', '墙' to '牆', '牌' to '牌', '牵' to '牽',
        '特' to '特', '状' to '狀', '犹' to '猶', '独' to '獨', '狭' to '狹', '狮' to '獅',
        '狱' to '獄', '猎' to '獵', '猪' to '豬', '猫' to '貓', '献' to '獻', '猴' to '猴',
        '玄' to '玄', '玉' to '玉', '玛' to '瑪', '环' to '環', '现' to '現', '玲' to '玲',
        '珊' to '珊', '珍' to '珍', '珠' to '珠', '班' to '班', '球' to '球', '理' to '理',
        '琉' to '琉', '琴' to '琴', '琼' to '瓊', '瑞' to '瑞', '瑶' to '瑤', '瓦' to '瓦',
        '瓶' to '瓶', '甜' to '甜', '产' to '產', '亩' to '畝', '毕' to '畢', '略' to '略',
        '番' to '番', '画' to '畫', '畅' to '暢', '界' to '界', '留' to '留', '疆' to '疆',
        '疗' to '療', '百' to '百', '盐' to '鹽', '监' to '監', '盖' to '蓋', '盘' to '盤',
        '盛' to '盛', '盟' to '盟', '卢' to '盧', '真' to '真', '眼' to '眼', '矶' to '磯',
        '矿' to '礦', '码' to '碼', '砖' to '磚', '砚' to '硯', '硕' to '碩', '确' to '確',
        '碱' to '鹼', '礁' to '礁', '礼' to '禮', '社' to '社', '祖' to '祖', '神' to '神',
        '祥' to '祥', '福' to '福', '禅' to '禪', '离' to '離', '秀' to '秀', '秋' to '秋',
        '科' to '科', '秦' to '秦', '积' to '積', '称' to '稱', '移' to '移', '程' to '程',
        '税' to '稅', '稳' to '穩', '稻' to '稻', '谷' to '谷', '空' to '空', '窑' to '窯',
        '窗' to '窗', '立' to '立', '站' to '站', '竞' to '競', '章' to '章', '童' to '童',
        '端' to '端', '竹' to '竹', '笔' to '筆', '笋' to '筍', '筑' to '築', '简' to '簡',
        '管' to '管', '箭' to '箭', '箱' to '箱', '节' to '節', '米' to '米', '类' to '類',
        '粮' to '糧', '粤' to '粵', '精' to '精', '糖' to '糖', '系' to '系', '约' to '約',
        '红' to '紅', '级' to '級', '纪' to '紀', '纬' to '緯', '纯' to '純', '纳' to '納',
        '纵' to '縱', '纷' to '紛', '纸' to '紙', '纹' to '紋', '纽' to '紐', '线' to '線',
        '练' to '練', '组' to '組', '细' to '細', '织' to '織', '终' to '終', '绍' to '紹',
        '经' to '經', '结' to '結', '绕' to '繞', '绘' to '繪', '给' to '給', '统' to '統',
        '继' to '繼', '绩' to '績', '绪' to '緒', '续' to '續', '维' to '維', '绵' to '綿',
        '绿' to '綠', '缅' to '緬', '缆' to '纜', '缓' to '緩', '编' to '編', '缘' to '緣',
        '缝' to '縫', '缩' to '縮', '网' to '網', '罗' to '羅', '罚' to '罰', '置' to '置',
        '美' to '美', '群' to '群', '义' to '義', '羽' to '羽', '翁' to '翁', '翠' to '翠',
        '翰' to '翰', '翱' to '翱', '翻' to '翻', '翼' to '翼', '耀' to '耀', '老' to '老',
        '考' to '考', '者' to '者', '耐' to '耐', '耕' to '耕', '耳' to '耳', '圣' to '聖',
        '闻' to '聞', '联' to '聯', '聪' to '聰', '声' to '聲', '职' to '職', '肃' to '肅',
        '肯' to '肯', '育' to '育', '胜' to '勝', '胡' to '胡', '胶' to '膠', '能' to '能',
        '腾' to '騰', '自' to '自', '致' to '致', '兴' to '興', '举' to '舉', '旧' to '舊',
        '舍' to '舍', '舒' to '舒', '舞' to '舞', '舟' to '舟', '航' to '航', '船' to '船',
        '舰' to '艦', '良' to '良', '色' to '色', '艺' to '藝', '艾' to '艾', '节' to '節',
        '芝' to '芝', '芦' to '蘆', '芬' to '芬', '花' to '花', '芳' to '芳', '苏' to '蘇',
        '苑' to '苑', '英' to '英', '茂' to '茂', '范' to '范', '茅' to '茅', '荆' to '荊',
        '草' to '草', '荣' to '榮', '荷' to '荷', '莲' to '蓮', '获' to '獲', '莱' to '萊',
        '菲' to '菲', '萌' to '萌', '营' to '營', '萧' to '蕭', '萨' to '薩', '落' to '落',
        '著' to '著', '葛' to '葛', '葡' to '葡', '董' to '董', '蒙' to '蒙',
        '蒲' to '蒲', '蓝' to '藍', '蓟' to '薊', '蓬' to '蓬', '莲' to '蓮', '蔡' to '蔡',
        '蒋' to '蔣', '蔬' to '蔬', '蔽' to '蔽', '蕉' to '蕉', '藏' to '藏', '藤' to '藤',
        '药' to '藥', '藩' to '藩', '虎' to '虎', '虹' to '虹', '虾' to '蝦', '蚀' to '蝕',
        '蜂' to '蜂', '蝶' to '蝶', '融' to '融', '螺' to '螺', '衡' to '衡', '衣' to '衣',
        '补' to '補', '表' to '表', '袋' to '袋', '装' to '裝', '裕' to '裕', '西' to '西',
        '要' to '要', '见' to '見', '观' to '觀', '规' to '規', '视' to '視', '览' to '覽',
        '觉' to '覺', '角' to '角', '解' to '解', '言' to '言', '誉' to '譽', '计' to '計',
        '讯' to '訊', '讨' to '討', '让' to '讓', '训' to '訓', '议' to '議', '记' to '記',
        '讲' to '講', '许' to '許', '论' to '論', '设' to '設', '访' to '訪', '证' to '證',
        '评' to '評', '识' to '識', '词' to '詞', '译' to '譯', '试' to '試', '诗' to '詩',
        '诚' to '誠', '话' to '話', '诞' to '誕', '询' to '詢', '该' to '該', '详' to '詳',
        '语' to '語', '误' to '誤', '说' to '說', '请' to '請', '诸' to '諸', '诺' to '諾',
        '读' to '讀', '课' to '課', '调' to '調', '谈' to '談', '谋' to '謀', '谓' to '謂',
        '谢' to '謝', '谨' to '謹', '谱' to '譜', '谷' to '谷', '丰' to '豐', '象' to '象',
        '豪' to '豪', '贝' to '貝', '贞' to '貞', '负' to '負', '贡' to '貢', '财' to '財',
        '责' to '責', '贤' to '賢', '败' to '敗', '账' to '賬', '货' to '貨', '质' to '質',
        '贪' to '貪', '贫' to '貧', '购' to '購', '贯' to '貫', '贱' to '賤', '贴' to '貼',
        '贵' to '貴', '贷' to '貸', '贸' to '貿', '费' to '費', '贺' to '賀', '贼' to '賊',
        '贾' to '賈', '资' to '資', '赏' to '賞', '赐' to '賜', '赔' to '賠', '赖' to '賴',
        '赛' to '賽', '赞' to '讚', '赠' to '贈', '赢' to '贏', '赣' to '贛', '赤' to '赤',
        '赫' to '赫', '走' to '走', '赵' to '趙', '起' to '起', '超' to '超', '越' to '越',
        '趋' to '趨', '足' to '足', '跃' to '躍', '路' to '路', '跳' to '跳', '踏' to '踏',
        '身' to '身', '车' to '車', '轧' to '軋', '轨' to '軌', '轩' to '軒', '转' to '轉',
        '轮' to '輪', '软' to '軟', '轻' to '輕', '载' to '載', '较' to '較', '辅' to '輔',
        '辆' to '輛', '辈' to '輩', '辉' to '輝', '辖' to '轄', '输' to '輸', '辛' to '辛',
        '辞' to '辭', '辩' to '辯', '辰' to '辰', '边' to '邊', '辽' to '遼', '达' to '達',
        '迁' to '遷', '过' to '過', '迈' to '邁', '迎' to '迎', '运' to '運', '近' to '近',
        '返' to '返', '还' to '還', '这' to '這', '进' to '進', '远' to '遠', '违' to '違',
        '连' to '連', '迟' to '遲', '迪' to '迪', '迫' to '迫', '述' to '述', '迷' to '迷',
        '追' to '追', '退' to '退', '送' to '送', '适' to '適', '逃' to '逃', '逆' to '逆',
        '选' to '選', '逊' to '遜', '透' to '透', '逐' to '逐', '递' to '遞', '途' to '途',
        '通' to '通', '逛' to '逛', '逝' to '逝', '速' to '速', '造' to '造', '逢' to '逢',
        '逻' to '邏', '遗' to '遺', '遥' to '遙', '道' to '道', '遵' to '遵', '避' to '避',
        '邀' to '邀', '邓' to '鄧', '那' to '那', '邦' to '邦', '邪' to '邪', '邮' to '郵',
        '邱' to '邱', '邻' to '鄰', '郁' to '郁', '郊' to '郊', '郎' to '郎', '郑' to '鄭',
        '郧' to '鄖', '部' to '部', '郭' to '郭', '都' to '都', '鄂' to '鄂', '乡' to '鄉',
        '邹' to '鄒', '郸' to '鄲', '配' to '配', '酒' to '酒', '酸' to '酸', '醉' to '醉',
        '醒' to '醒', '采' to '采', '释' to '釋', '里' to '里', '重' to '重', '野' to '野',
        '量' to '量', '金' to '金', '针' to '針', '钉' to '釘', '钙' to '鈣', '钝' to '鈍',
        '钟' to '鐘', '钠' to '鈉', '钢' to '鋼', '钦' to '欽', '钧' to '鈞', '钨' to '鎢',
        '钩' to '鉤', '钮' to '鈕', '钱' to '錢', '钳' to '鉗', '钻' to '鑽', '钾' to '鉀',
        '铁' to '鐵', '铂' to '鉑', '铃' to '鈴', '铅' to '鉛', '铆' to '鉚', '铜' to '銅',
        '铝' to '鋁', '铭' to '銘', '铬' to '鉻', '银' to '銀', '铸' to '鑄', '铺' to '鋪',
        '链' to '鏈', '销' to '銷', '锁' to '鎖', '锅' to '鍋', '锋' to '鋒', '锌' to '鋅',
        '锐' to '銳', '错' to '錯', '锡' to '錫', '锦' to '錦', '键' to '鍵', '锯' to '鋸',
        '锰' to '錳', '锲' to '鍥', '镀' to '鍍', '镇' to '鎮', '镍' to '鎳', '镜' to '鏡',
        '长' to '長', '门' to '門', '闪' to '閃', '闭' to '閉', '问' to '問', '闯' to '闖',
        '闰' to '閏', '闲' to '閒', '间' to '間', '闷' to '悶', '闸' to '閘', '闹' to '鬧',
        '闻' to '聞', '闽' to '閩', '阁' to '閣', '阀' to '閥', '阅' to '閱', '防' to '防',
        '阳' to '陽', '阴' to '陰', '阵' to '陣', '阶' to '階', '阻' to '阻', '阿' to '阿',
        '附' to '附', '际' to '際', '陆' to '陸', '陇' to '隴', '陈' to '陳', '降' to '降',
        '限' to '限', '陕' to '陝', '院' to '院', '除' to '除', '险' to '險', '陵' to '陵',
        '陶' to '陶', '陷' to '陷', '隆' to '隆', '随' to '隨', '隐' to '隱', '隔' to '隔',
        '障' to '障', '隶' to '隸', '难' to '難', '雄' to '雄', '雅' to '雅', '集' to '集',
        '雕' to '雕', '雨' to '雨', '雪' to '雪', '云' to '雲', '零' to '零', '雷' to '雷',
        '雾' to '霧', '电' to '電', '需' to '需', '震' to '震', '霍' to '霍', '霞' to '霞',
        '霜' to '霜', '露' to '露', '霸' to '霸', '青' to '青', '静' to '靜', '非' to '非',
        '靠' to '靠', '面' to '面', '革' to '革', '鞋' to '鞋', '鞍' to '鞍', '韩' to '韓',
        '音' to '音', '韵' to '韻', '页' to '頁', '顶' to '頂', '项' to '項', '顺' to '順',
        '须' to '須', '顽' to '頑', '顾' to '顧', '顿' to '頓', '颁' to '頒', '颂' to '頌',
        '预' to '預', '领' to '領', '颇' to '頗', '颈' to '頸', '频' to '頻', '颗' to '顆',
        '题' to '題', '颜' to '顏', '额' to '額', '风' to '風', '飘' to '飄', '飞' to '飛',
        '食' to '食', '饭' to '飯', '饮' to '飲', '饰' to '飾', '饱' to '飽', '饼' to '餅',
        '馆' to '館', '首' to '首', '香' to '香', '马' to '馬', '驱' to '驅', '驳' to '駁',
        '驻' to '駐', '驼' to '駝', '驾' to '駕', '驶' to '駛', '驹' to '駒', '验' to '驗',
        '骑' to '騎', '骗' to '騙', '骚' to '騷', '骤' to '驟', '骨' to '骨', '高' to '高',
        '魏' to '魏', '魔' to '魔', '鱼' to '魚', '鲁' to '魯', '鲍' to '鮑', '鲜' to '鮮',
        '鲤' to '鯉', '鲸' to '鯨', '鸟' to '鳥', '鸡' to '雞', '鸣' to '鳴', '鸥' to '鷗',
        '鸦' to '鴉', '鸭' to '鴨', '鸿' to '鴻', '鸽' to '鴿', '鹅' to '鵝', '鹏' to '鵬',
        '鹤' to '鶴', '鹰' to '鷹', '鹿' to '鹿', '麦' to '麥', '麻' to '麻', '黄' to '黃',
        '黎' to '黎', '黑' to '黑', '默' to '默', '鼎' to '鼎', '鼓' to '鼓', '齐' to '齊',
        '齿' to '齒', '龄' to '齡', '龙' to '龍', '龟' to '龜',
    )

    fun toTraditional(input: String): String {
        if (input.isBlank()) return input
        var text = input
        for ((s, t) in phraseOverrides) {
            if (text.contains(s)) {
                text = text.replace(s, t)
            }
        }
        // Apply Android ICU Simplified-Traditional transliterator when running on Android API 29+
        val icu = icuTransliterator
        if (icu != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                text = (icu as android.icu.text.Transliterator).transliterate(text)
            }
        }
        // Fallback pass for API 26-28 and JVM unit tests
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(charFallbackMap[ch] ?: ch)
        }
        return sb.toString()
    }

    fun convertCity(city: CityLocation): CityLocation {
        val convertedName = toTraditional(city.name)
        val convertedRegion = toTraditional(city.region)
        val convertedCountry = toTraditional(city.country)
        if (convertedName == city.name &&
            convertedRegion == city.region &&
            convertedCountry == city.country
        ) {
            return city
        }
        return city.copy(
            name = convertedName,
            region = convertedRegion,
            country = convertedCountry,
        )
    }
}

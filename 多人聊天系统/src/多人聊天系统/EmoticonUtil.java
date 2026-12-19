// EmoticonUtil.java
package 多人聊天系统;

import java.util.HashMap;
import java.util.Map;

public class EmoticonUtil {
    // 表情代码与图片文件名的映射
    private static final Map<String, String> EMOTICON_MAP = new HashMap<>();
    
    static {
        // 初始化表情映射
        EMOTICON_MAP.put(":小丑:", "1.png");
        EMOTICON_MAP.put(":被打:", "2.png");
        EMOTICON_MAP.put(":龙哥:", "3.png");
    }
    
    // 获取所有表情代码
    public static String[] getAllEmoticonCodes() {
        return EMOTICON_MAP.keySet().toArray(new String[0]);
    }
    
    // 检查是否为表情代码
    public static boolean isEmoticon(String code) {
        return EMOTICON_MAP.containsKey(code);
    }
    
    // 获取表情图片路径
    public static String getEmoticonPath(String code) {
        return "emoticons/" + EMOTICON_MAP.get(code);
    }
}
import java.lang.reflect.*;
import java.util.*;
public class TempParser {
    public static void main(String[] args) throws Exception {
        Method parseCommand = Main.class.getDeclaredMethod("parseCommand", String.class);
        parseCommand.setAccessible(true);

        List<String> t1 = (List<String>) parseCommand.invoke(null, "echo List of files: > /tmp/cow/owl.md");
        System.out.println(t1);
        List<String> t2 = (List<String>) parseCommand.invoke(null, "ls -1 /tmp/dog >> /tmp/cow/owl.md");
        System.out.println(t2);
    }
}

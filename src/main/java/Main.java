import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

public class Main {
    static class Job{
        int jobNumber;
        Process process;
        String command;
        boolean donePrinted;

        Job(int jobNumber, Process process, String command){
            this.jobNumber = jobNumber;
            this.process = process;
            this.command = command;
            this.donePrinted = false;
        }
    }

    public static void main(String[] args) throws Exception {
        Path currentDirectory = Paths.get(System.getProperty("user.dir"));
        List<Job> jobs = new ArrayList<>();

        try (Scanner sc = new Scanner(System.in)) {

            while (true) {

                System.out.print("$ ");
                if (!sc.hasNextLine()) {
                    break;
                }
                String command = sc.nextLine();
                if (command.isEmpty()) {
                    continue;
                }
                if (command.equals("exit")) {
                    break;
                }

                if (command.equals("pwd")) {
                    System.out.println(currentDirectory.toAbsolutePath());
                    reapJobs(jobs);
                    continue;
                }

                if (command.equals("jobs")) {
                    int size = jobs.size();

                    List<Job> jobsToRemove = new ArrayList<>();

                    for(int i = 0; i < jobs.size(); i++){
                        Job job = jobs.get(i);

                        char marker = ' ';

                        if(i == size - 1){
                            marker = '+';
                        }else if(i == size - 2){
                            marker = '-';
                        }

                        if(job.process.isAlive()){
                            System.out.printf(
                                "[%d]%c  %-24s%s%n",
                                job.jobNumber,
                                marker,
                                "Running",
                                job.command
                            );
                        }else{
                            System.out.printf(
                                "[%d]%c  %-24s%s%n",
                                job.jobNumber,
                                marker,
                                "Done",
                                job.command.replaceAll("\\s*&\\s*$", "")
                            );

                            jobsToRemove.add(job);
                        }
                    }

                    jobs.removeAll(jobsToRemove);

                    continue;
                }

                List<String> parts = parseCommand(command);                
                if(parts.isEmpty()){
                    continue;
                }

                boolean background = false;

                if(!parts.isEmpty() &&
                   parts.get(parts.size() - 1).equals("&")){

                    background = true;
                    parts.remove(parts.size() - 1);
                }

                int pipeIndex = parts.indexOf("|");

                if(pipeIndex != -1){
                    executePipeline(
                        parts,
                        pipeIndex,
                        currentDirectory
                    );

                    reapJobs(jobs);
                    continue;
                }

                String stdoutFile = null;
                String stderrFile = null;
                boolean appendStdout = false;
                boolean appendStderr = false;


                for(int i = 0; i < parts.size(); i++){
                    if(parts.get(i).equals(">") ||
                    parts.get(i).equals("1>")){

                        stdoutFile = parts.get(i + 1);

                        parts = new ArrayList<>(
                            parts.subList(0, i)
                        );

                        break;
                    }

                    if(parts.get(i).equals(">>") ||
                    parts.get(i).equals("1>>")){

                        stdoutFile = parts.get(i + 1);
                        appendStdout = true;

                        parts = new ArrayList<>(
                            parts.subList(0, i)
                        );

                        break;
                    }

                    if(parts.get(i).equals("2>>")){
                        stderrFile = parts.get(i + 1);
                        appendStderr = true;

                        parts = new ArrayList<>(
                            parts.subList(0, i)
                        );

                        break;
                    }

                    if(parts.get(i).equals("2>")){
                        stderrFile = parts.get(i + 1);
                        parts = new ArrayList<>(
                            parts.subList(0, i)
                        );
                        break;
                    }
                }

                if(parts.get(0).equals("echo")){
                    String output = String.join(
                        " ",
                        parts.subList(1, parts.size())
                    );

                    if(stdoutFile != null){
                        if(appendStdout){
                            Files.writeString(
                                Paths.get(stdoutFile),
                                output + System.lineSeparator(),
                                StandardOpenOption.CREATE,
                                StandardOpenOption.APPEND
                            );
                        }else{
                            Files.writeString(
                                Paths.get(stdoutFile),
                                output + System.lineSeparator()
                            );
                        }
                    }else{
                        System.out.println(output);
                    }
                    if(stderrFile != null){
                        if(appendStderr){
                            Files.writeString(
                                Paths.get(stderrFile),
                                "",
                                StandardOpenOption.CREATE,
                                StandardOpenOption.APPEND
                            );
                        }else{
                            Files.writeString(
                                Paths.get(stderrFile),
                                ""
                            );
                        }
                    }
                    
                    reapJobs(jobs);
                    continue;
                }

                if (command.startsWith("type ")) {
                    String arg = command.substring(5);

                if (arg.equals("echo")
                        || arg.equals("exit")
                        || arg.equals("type")
                        || arg.equals("pwd")
                        || arg.equals("cd")
                        || arg.equals("jobs")) {

                        System.out.println(arg + " is a shell builtin");
                        reapJobs(jobs);
                        continue;
                    }
                    Path executable = findExecutable(arg);

                    if (executable != null) {
                        System.out.println(arg + " is " + executable);
                    } else {
                        System.out.println(arg + ": not found");
                    }

                    reapJobs(jobs);
                    continue;
                }

                if(command.startsWith("cd ")){
                    String target = command.substring(3);
                    Path newDir;

                    if(target.equals("~")){
                        newDir = Paths.get(System.getenv("HOME"));
                    } else if(Paths.get(target).isAbsolute()){
                        newDir = Paths.get(target);
                    } else {
                        newDir = currentDirectory.resolve(target);
                    }

                    newDir = newDir.normalize();

                    if(Files.exists(newDir) && Files.isDirectory(newDir)){
                        currentDirectory = newDir;
                    } else {
                        System.out.println("cd: " + target + ": No such file or directory");
                    }

                    reapJobs(jobs);
                    continue;
                }

            Path executable = findExecutable(parts.get(0));

            if(executable != null){
                ProcessBuilder pb = new ProcessBuilder(parts)
                        .directory(currentDirectory.toFile());

                pb.redirectInput(
                    ProcessBuilder.Redirect.INHERIT
                );

            if(stdoutFile != null){
                if(appendStdout){
                    pb.redirectOutput(
                        ProcessBuilder.Redirect.appendTo(
                            new File(stdoutFile)
                        )
                    );
                }else{
                    pb.redirectOutput(
                        new File(stdoutFile)
                    );
                }
            }else{
                pb.redirectOutput(
                    ProcessBuilder.Redirect.INHERIT
                );
            }

                if(stderrFile != null){
                    if(appendStderr){
                        pb.redirectError(
                            ProcessBuilder.Redirect.appendTo(
                                new File(stderrFile)
                            )
                        );
                    }else{
                        pb.redirectError(
                            new File(stderrFile)
                        );
                    }
                }else{
                    pb.redirectError(
                        ProcessBuilder.Redirect.INHERIT
                    );
                }

                Process process = pb.start();

                if(background){
                    int jobNumber = getNextJobNumber(jobs);

                    jobs.add(
                        new Job(
                            jobNumber,
                            process,
                            command
                        )
                    );

                    System.out.println(
                        "[" + jobNumber + "] " +
                        process.pid()
                    );
                }else{
                    process.waitFor();
                }
                reapJobs(jobs);
                continue;
            }
                System.out.println(command + ": command not found");
                reapJobs(jobs);
            }
        }
    }

    private static Path findExecutable(String command) {
        String pathEnv = System.getenv("PATH");

        if (pathEnv == null) {
            return null;
        }

        for (String dir : pathEnv.split(File.pathSeparator)) {
            Path path = Paths.get(dir, command);

            if (Files.exists(path) && Files.isExecutable(path)) {
                return path;
            }
        }

        return null;
    }

    private static int getNextJobNumber(List<Job> jobs){
        int num = 1;

        while(true){
            boolean used = false;

            for(Job job : jobs){
                if(job.jobNumber == num){
                    used = true;
                    break;
                }
            }

            if(!used){
                return num;
            }

            num++;
        }
    }

    private static void executePipeline(
        List<String> parts,
        int pipeIndex,
        Path currentDirectory
    ) throws Exception {
        List<String> firstCommand = new ArrayList<>(
            parts.subList(0, pipeIndex)
        );
        List<String> secondCommand = new ArrayList<>(
            parts.subList(pipeIndex + 1, parts.size())
        );

        if(firstCommand.isEmpty() || secondCommand.isEmpty()){
            System.out.println(String.join(" ", parts) + ": command not found");
            return;
        }

        boolean firstBuiltin = isBuiltin(firstCommand.get(0));
        boolean secondBuiltin = isBuiltin(secondCommand.get(0));

        if(!firstBuiltin && findExecutable(firstCommand.get(0)) == null){
            System.out.println(firstCommand.get(0) + ": command not found");
            return;
        }

        if(!secondBuiltin && findExecutable(secondCommand.get(0)) == null){
            System.out.println(secondCommand.get(0) + ": command not found");
            return;
        }

        if(firstBuiltin && secondBuiltin){
            System.out.print(runBuiltinForPipeline(secondCommand, currentDirectory));
            return;
        }

        if(firstBuiltin){
            ProcessBuilder second = new ProcessBuilder(secondCommand)
                    .directory(currentDirectory.toFile());

            second.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            second.redirectError(ProcessBuilder.Redirect.INHERIT);

            Process secondProcess = second.start();

            try(OutputStream stdin = secondProcess.getOutputStream()){
                stdin.write(
                    runBuiltinForPipeline(firstCommand, currentDirectory)
                            .getBytes(StandardCharsets.UTF_8)
                );
            }

            secondProcess.waitFor();
            return;
        }

        if(secondBuiltin){
            ProcessBuilder first = new ProcessBuilder(firstCommand)
                    .directory(currentDirectory.toFile());

            first.redirectInput(ProcessBuilder.Redirect.INHERIT);
            first.redirectError(ProcessBuilder.Redirect.INHERIT);

            Process firstProcess = first.start();
            firstProcess.getInputStream().close();

            System.out.print(runBuiltinForPipeline(secondCommand, currentDirectory));

            if(!firstProcess.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)){
                firstProcess.destroyForcibly();
                firstProcess.waitFor();
            }

            return;
        }

        ProcessBuilder first = new ProcessBuilder(firstCommand)
                .directory(currentDirectory.toFile());
        ProcessBuilder second = new ProcessBuilder(secondCommand)
                .directory(currentDirectory.toFile());

        first.redirectInput(ProcessBuilder.Redirect.INHERIT);
        first.redirectError(ProcessBuilder.Redirect.INHERIT);
        second.redirectOutput(ProcessBuilder.Redirect.INHERIT);
        second.redirectError(ProcessBuilder.Redirect.INHERIT);

        List<Process> processes = ProcessBuilder.startPipeline(
            Arrays.asList(first, second)
        );

        Process firstProcess = processes.get(0);
        Process secondProcess = processes.get(1);

        secondProcess.waitFor();

        if(firstProcess.isAlive()){
            firstProcess.destroy();

            if(!firstProcess.waitFor(1, java.util.concurrent.TimeUnit.SECONDS)){
                firstProcess.destroyForcibly();
                firstProcess.waitFor();
            }
        }
    }

    private static boolean isBuiltin(String command){
        return command.equals("echo")
                || command.equals("exit")
                || command.equals("type")
                || command.equals("pwd")
                || command.equals("cd")
                || command.equals("jobs");
    }

    private static String runBuiltinForPipeline(
        List<String> command,
        Path currentDirectory
    ){
        String name = command.get(0);

        if(name.equals("echo")){
            return String.join(
                " ",
                command.subList(1, command.size())
            ) + System.lineSeparator();
        }

        if(name.equals("pwd")){
            return currentDirectory.toAbsolutePath() + System.lineSeparator();
        }

        if(name.equals("type")){
            if(command.size() < 2){
                return "";
            }

            String arg = command.get(1);

            if(isBuiltin(arg)){
                return arg + " is a shell builtin" + System.lineSeparator();
            }

            Path executable = findExecutable(arg);

            if(executable != null){
                return arg + " is " + executable + System.lineSeparator();
            }

            return arg + ": not found" + System.lineSeparator();
        }

        return "";
    }

    private static void reapJobs(List<Job> jobs){
        int size = jobs.size();

        for(int i = 0; i < jobs.size(); i++){
            Job job = jobs.get(i);

            if(!job.process.isAlive()){
                char marker = ' ';

                if(i == size - 1){
                    marker = '+';
                }else if(i == size - 2){
                    marker = '-';
                }

                System.out.printf(
                    "[%d]%c  %-24s%s%n",
                    job.jobNumber,
                    marker,
                    "Done",
                    job.command.replaceAll("\\s*&\\s*$", "")
                );
            }
        }

        jobs.removeIf(job -> !job.process.isAlive());
    }

    private static List<String> parseCommand(String command){
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for(int i = 0; i < command.length(); i++){
            char c = command.charAt(i);
            
            if(inDoubleQuote && c == '\\'){
                if(i + 1 < command.length()){
                    char next = command.charAt(i + 1);

                    if(next == '"' || next == '\\'){
                        current.append(next);
                        i++;
                        continue;
                    }
                }

                current.append(c);
                continue;
            }

            if(c == '\'' && !inDoubleQuote){
                inSingleQuote = !inSingleQuote;
                continue;
            }

            if(c == '"' && !inSingleQuote){
                inDoubleQuote = !inDoubleQuote;
                continue;
            }
            if(c == '\\' &&
            !inSingleQuote &&
            !inDoubleQuote){

                if(i + 1 < command.length()){
                    current.append(command.charAt(i + 1));
                    i++;
                }

                continue;
            }            

            if(Character.isWhitespace(c) &&
            !inSingleQuote &&
            !inDoubleQuote){

                if(current.length() > 0){
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            }else if(c == '|' &&
            !inSingleQuote &&
            !inDoubleQuote){

                if(current.length() > 0){
                    tokens.add(current.toString());
                    current.setLength(0);
                }

                tokens.add(String.valueOf(c));
            }else{
                current.append(c);
            }
        }

        if(current.length() > 0){
            tokens.add(current.toString());
        }

        return tokens;
    }
}

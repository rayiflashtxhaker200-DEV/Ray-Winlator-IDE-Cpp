package com.winlator.ide;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Generates Windows batch scripts and GCC response files executed inside the Wine container.
 */
public final class BuildScriptGenerator {
    private final File editorDirectory;
    private final String windowsEditorDirectory;

    public BuildScriptGenerator(File editorDirectory, String windowsEditorDirectory) {
        this.editorDirectory = editorDirectory;
        this.windowsEditorDirectory = windowsEditorDirectory;
    }

    public void ensureBuildScript() throws IOException {
        String root = windowsEditorDirectory;
        String script = "@echo off\r\n" +
            "title Winlator IDE - TDM-GCC 9.2.0 64-bit\r\n" +
            "cd /d \"" + root + "\"\r\n" +
            "set \"SOURCE_FILE=%~1\"\r\n" +
            "set \"RUN_MODE=%~2\"\r\n" +
            "set \"PROJECT_DIR=%~3\"\r\n" +
            "set \"BUILD_RESULT=1\"\r\n" +
            "set \"PROJECT_PUSHED=\"\r\n" +
            "if \"%PROJECT_DIR%\"==\"\" set \"PROJECT_DIR=" + root + "\"\r\n" +
            "if exist \"compile_errors.txt\" del /q \"compile_errors.txt\"\r\n" +
            "if exist \"compile_status.txt\" del /q \"compile_status.txt\"\r\n" +
            "if exist \"compile_log.txt\" del /q \"compile_log.txt\"\r\n" +
            "if exist \"run_log.txt\" del /q \"run_log.txt\"\r\n" +
            "if exist \"run_exit_code.txt\" del /q \"run_exit_code.txt\"\r\n" +
            "if exist \"run_started.txt\" del /q \"run_started.txt\"\r\n" +
            "if exist \"run_finished.txt\" del /q \"run_finished.txt\"\r\n" +
            "echo [Winlator IDE] Working dir: " + root + ">\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg1: \"%~1\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg2: \"%~2\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Raw arg3: \"%~3\">>\"compile_log.txt\"\r\n" +
            "echo [Winlator IDE] Project dir: %PROJECT_DIR%>>\"compile_log.txt\"\r\n" +
            "echo RUNNING>\"compile_status.txt\"\r\n" +
            "if exist \"cancel_requested.flag\" goto compile_cancelled\r\n" +
            "set \"COMPILER_BIN=" + root + "\\compiler\\TDM-GCC-64\\bin\\\"\r\n" +
            "if not exist \"%COMPILER_BIN%g++.exe\" (\r\n" +
            "    for /r \"" + root + "\\compiler\" %%F in (g++.exe) do set \"COMPILER_BIN=%%~dpF\"\r\n" +
            ")\r\n" +
            "set \"COMPILER_GCC=%COMPILER_BIN%gcc.exe\"\r\n" +
            "set \"COMPILER_GXX=%COMPILER_BIN%g++.exe\"\r\n" +
            "set \"PATH=%COMPILER_BIN%;%PATH%\"\r\n" +
            "echo [Winlator IDE] Compiler bin: %COMPILER_BIN%>>\"compile_log.txt\"\r\n" +
            "if \"%SOURCE_FILE%\"==\"\" (\r\n" +
            "    echo [ERROR] No source file was specified.>>\"compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "pushd \"%PROJECT_DIR%\"\r\n" +
            "if errorlevel 1 (\r\n" +
            "    echo [ERROR] Project directory was not found: %PROJECT_DIR%>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "set \"PROJECT_PUSHED=1\"\r\n" +
            "if not exist \"%SOURCE_FILE%\" (\r\n" +
            "    echo [ERROR] Source file was not found: \"%SOURCE_FILE%\">>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "echo [Winlator IDE] Building \"%SOURCE_FILE%\">>\"" + root + "\\compile_log.txt\"\r\n" +
            "for %%F in (\"%SOURCE_FILE%\") do set \"EXT=%%~xF\"\r\n" +
            "if /I \"%EXT%\"==\".bat\" goto run_batch\r\n" +
            "if /I \"%EXT%\"==\".ps1\" goto run_powershell\r\n" +
            "if /I not \"%RUN_MODE%\"==\"build-only\" if exist \"build\\.winlator\\skip_build.flag\" if exist \"build\\app.exe\" (\r\n" +
            "    echo [Winlator IDE] Running existing build: build\\app.exe>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto build_succeeded\r\n" +
            ")\r\n" +
            "if not exist \"build\\.winlator\\compile_sources.bat\" (\r\n" +
            "    echo [ERROR] Project build files are missing. Rebuild the project from the IDE.>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto compile_error\r\n" +
            ")\r\n" +
            "if not exist \"build\" mkdir \"build\"\r\n" +
            "call \"build\\.winlator\\compile_sources.bat\"\r\n" +
            "set \"STEP_EXIT=%errorlevel%\"\r\n" +
            "if \"%STEP_EXIT%\"==\"2\" goto compile_cancelled\r\n" +
            "if not \"%STEP_EXIT%\"==\"0\" goto compile_error\r\n" +
            "if exist \"" + root + "\\cancel_requested.flag\" goto compile_cancelled\r\n" +
            "if exist \"build\\.winlator\\skip_link.flag\" if exist \"build\\app.exe\" (\r\n" +
            "    echo [Winlator IDE] Binary up-to-date: build\\app.exe>>\"" + root + "\\compile_log.txt\"\r\n" +
            "    goto build_succeeded\r\n" +
            ")\r\n" +
            "if exist \"build\\app.exe\" del /q \"build\\app.exe\"\r\n" +
            "echo [Winlator IDE] Linking build\\app.exe>>\"" + root + "\\compile_log.txt\"\r\n" +
            "\"%COMPILER_GXX%\" @build\\.winlator\\build_objects.txt @build\\.winlator\\build_linker_flags.txt -o \"build\\app.exe\" >> \"" + root + "\\compile_log.txt\" 2>&1\r\n" +
            "if errorlevel 1 goto compile_error\r\n" +
            ":build_succeeded\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "echo [BUILD SUCCEEDED]>>\"" + root + "\\compile_log.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"build-only\" goto finish\r\n" +
            "if exist \"" + root + "\\cancel_requested.flag\" goto compile_cancelled\r\n" +
            "echo started>\"" + root + "\\run_started.txt\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"cli\" goto run_cli\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "goto report_exit\r\n" +
            "\r\n" +
            ":run_cli\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "\r\n" +
            ":report_exit\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":run_batch\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "if /I \"%RUN_MODE%\"==\"cli\" goto run_batch_cli\r\n" +
            "call \"%SOURCE_FILE%\"\r\n" +
            "goto run_batch_result\r\n" +
            ":run_batch_cli\r\n" +
            "call \"%SOURCE_FILE%\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            ":run_batch_result\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":run_powershell\r\n" +
            "echo SUCCESS>\"" + root + "\\compile_status.txt\"\r\n" +
            "powershell -NoProfile -ExecutionPolicy Bypass -File \"%SOURCE_FILE%\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            "set \"BUILD_RESULT=0\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":compile_cancelled\r\n" +
            "echo CANCELLED>\"" + root + "\\compile_status.txt\"\r\n" +
            "echo [BUILD CANCELLED]>>\"" + root + "\\compile_log.txt\"\r\n" +
            "set \"BUILD_RESULT=2\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":compile_error\r\n" +
            "echo FAILED>\"" + root + "\\compile_status.txt\"\r\n" +
            "echo [BUILD FAILED]>>\"" + root + "\\compile_log.txt\"\r\n" +
            "copy /y \"" + root + "\\compile_log.txt\" \"" + root + "\\compile_errors.txt\" >nul\r\n" +
            "type \"" + root + "\\compile_log.txt\"\r\n" +
            "set \"BUILD_RESULT=1\"\r\n" +
            "goto finish\r\n" +
            "\r\n" +
            ":finish\r\n" +
            "if exist \"" + root + "\\run_started.txt\" echo done>\"" + root + "\\run_finished.txt\"\r\n" +
            "if /I not \"%RUN_MODE%\"==\"build-only\" if not exist \"" + root + "\\run_finished.txt\" echo done>\"" + root + "\\run_finished.txt\"\r\n" +
            "if defined PROJECT_PUSHED popd\r\n" +
            "exit /b %BUILD_RESULT%\r\n";
        writeText(new File(editorDirectory, "build_and_run.bat"), script);
    }

    public void writeCompileSourcesScript(File internalDirectory, List<ProjectBuildManager.CompileUnit> units)
        throws IOException {
        StringBuilder compileCommands = new StringBuilder("@echo off\r\n");
        StringBuilder objectArguments = new StringBuilder();
        for (ProjectBuildManager.CompileUnit unit : units) {
            objectArguments.append(responseQuote(unit.objectRelative)).append('\n');
            if (!unit.needsCompile) {
                compileCommands.append("echo [Winlator IDE] Up-to-date: ")
                    .append(unit.windowsSource)
                    .append(" >> \"")
                    .append(windowsEditorDirectory)
                    .append("\\compile_log.txt\"\r\n");
                continue;
            }
            String responseFile = unit.cSource
                ? "build\\.winlator\\build_c_flags.txt"
                : "build\\.winlator\\build_flags.txt";
            String compiler = unit.cSource ? "%COMPILER_GCC%" : "%COMPILER_GXX%";
            compileCommands.append("if exist \"").append(windowsEditorDirectory)
                .append("\\cancel_requested.flag\" exit /b 2\r\n")
                .append("echo [Winlator IDE] Compiling ").append(unit.windowsSource)
                .append(" >> \"").append(windowsEditorDirectory).append("\\compile_log.txt\"\r\n")
                .append('"').append(compiler).append("\" @")
                .append(responseFile).append(" -MMD -MF \"").append(unit.windowsDep)
                .append("\" -c \"").append(unit.windowsSource)
                .append("\" -o \"").append(unit.windowsObject)
                .append("\" >> \"").append(windowsEditorDirectory)
                .append("\\compile_log.txt\" 2>&1\r\n")
                .append("if errorlevel 1 exit /b 1\r\n");
        }
        writeText(new File(internalDirectory, "compile_sources.bat"), compileCommands.toString());
        writeText(new File(internalDirectory, "build_objects.txt"), objectArguments.toString());
    }

    public void writeCommandFiles(String windowsProjectDirectory, String sourceArgument,
                                  String runMode) throws IOException {
        String launcher = "@echo off\r\n" +
            "call \"" + windowsEditorDirectory + "\\build_and_run.bat\" \"" +
            sourceArgument + "\" \"" + runMode + "\" \"" + windowsProjectDirectory + "\"\r\n" +
            "exit /b %errorlevel%\r\n";
        writeText(new File(editorDirectory, "ide_run.bat"), launcher);
        writeRunProgramScript(windowsProjectDirectory);
    }

    private void writeRunProgramScript(String windowsProjectDirectory) throws IOException {
        String root = windowsEditorDirectory;
        String script = "@echo off\r\n" +
            "echo started>\"" + root + "\\run_started.txt\"\r\n" +
            "cd /d \"" + windowsProjectDirectory + "\"\r\n" +
            "if exist \"" + root + "\\run_finished.txt\" del /q \"" + root + "\\run_finished.txt\"\r\n" +
            "if exist \"" + root + "\\run_exit_code.txt\" del /q \"" + root + "\\run_exit_code.txt\"\r\n" +
            "if exist \"" + root + "\\run_log.txt\" del /q \"" + root + "\\run_log.txt\"\r\n" +
            "if not exist \"build\\app.exe\" (\r\n" +
            "    echo [ERROR] build\\app.exe was not found.>\"" + root + "\\run_log.txt\"\r\n" +
            "    echo 1 >\"" + root + "\\run_exit_code.txt\"\r\n" +
            "    goto finished\r\n" +
            ")\r\n" +
            "\"build\\app.exe\" > \"" + root + "\\run_log.txt\" 2>&1\r\n" +
            "set \"EXIT_CODE=%errorlevel%\"\r\n" +
            "echo Program exited with code: %EXIT_CODE%>>\"" + root + "\\run_log.txt\"\r\n" +
            "echo %EXIT_CODE%>\"" + root + "\\run_exit_code.txt\"\r\n" +
            ":finished\r\n" +
            "echo done>\"" + root + "\\run_finished.txt\"\r\n";
        writeText(new File(editorDirectory, "run_program.bat"), script);
    }

    public static String responseQuote(String argument) {
        if (argument.indexOf(' ') < 0 && argument.indexOf('\t') < 0 && argument.indexOf('"') < 0) {
            return argument;
        }
        return "\"" + argument.replace("\"", "\\\"") + "\"";
    }

    public static void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Unable to create directory: " + parent);
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(
            new FileOutputStream(file), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }
}

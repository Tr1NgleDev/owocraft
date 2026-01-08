package dev.sebastianb.owocraft.client.owo_api.impl.bindings.python;

import dev.sebastianb.owocraft.Owocraft;
import dev.sebastianb.owocraft.client.owo_api.interfaces.bindings.PythonRunnerManager;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import org.python.core.PyException;
import org.python.util.PythonInterpreter;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.logging.Level;

public enum PythonRunnerManagerImpl implements PythonRunnerManager {
    INSTANCE;

    // TODO: make this just seperated into this class only
    public HashMap<String, PythonScriptInformation> allLoadedScripts = new HashMap<>();

    private static boolean initializedPython = false;

    private final String pythonScriptPath = FabricLoader.getInstance().getConfigDir().resolve("owocraft/python/").toString();

    @Override
    public HashMap<String, PythonScriptInformation> getPythonScripts() {
        return allLoadedScripts;
    }

    @Override
    public void reloadWithScript(HashMap<String, PythonScriptInformation> pythonScriptInformationHashMap) {

        pythonScriptInformationHashMap.forEach((key, value) -> {

            for (Field field : PythonScriptInformation.class.getDeclaredFields()) {
                field.setAccessible(true);
                try {
                    if (field.get(value) == null) {
                        PythonScriptInformation existingScriptInfo = allLoadedScripts.get(key);
                        if (existingScriptInfo != null) {
                            field.set(value, field.get(existingScriptInfo));
                        }
                    }
                } catch (IllegalAccessException e) {
                    throw new RuntimeException("Error replacing null values...", e);
                }
            }

        });

        allLoadedScripts = pythonScriptInformationHashMap;

        stopAllPythonScripts();
        allRunningScripts.clear();
    }

    @Override
    public boolean initPythonScriptPath(String modID, String scriptName, String eventName) {
        // create a single instance of PythonInterpreter to initialize it.
        if (!initializedPython)
        {
            PythonInterpreter interpreter = new PythonInterpreter();
            initializedPython = true;
        }
        if (allLoadedScripts.containsKey(eventName)) {
            Owocraft.getLogger().log(Level.WARNING, "Python script for event " + eventName + " is already in use!");
            return false;
        }
        try {
            String script = createOrGetScript(modID, scriptName);
            allLoadedScripts.put(modID + ":" + eventName, new PythonScriptInformation(script, eventName));
            return true;
        } catch (IOException e) {
            throw new RuntimeException("Error reading the python script...", e);
        }
    }

    private String createOrGetScript(String modID, String scriptName) throws IOException {
        Path scriptPath = Paths.get(pythonScriptPath + "/" + modID + "/" + scriptName);
        if (Files.notExists(scriptPath.getParent())) {
            Files.createDirectories(scriptPath.getParent());
        }
        if (Files.notExists(scriptPath)) {
            Files.createFile(scriptPath);
        }
        String script = Files.readString(scriptPath);
        return script;
    }

    private final Map<String, ArrayList<Thread>> allRunningScripts = new HashMap<>();


    @Override
    public void stopPythonScript(String eventName) {
        if (allRunningScripts.containsKey(eventName)) {
            for (Thread thread : allRunningScripts.get(eventName)) {
                if (thread != null) {
                    thread.interrupt();
                }
            }
        }
    }

    @Override
    public void stopAllPythonScripts() {
        for (String eventName : allRunningScripts.keySet()) {
            stopPythonScript(eventName);
        }
    }

    long currentTime = System.currentTimeMillis();

    @Override
    public void runPythonScript(String modID, String event, PairedVariableArgument... args) {

        PythonScriptInformation scriptInfo = allLoadedScripts.get(modID + ":" + event);

        if (scriptInfo != null) {
            if (scriptInfo.runEvent.isEmpty()) {
                runPythonCodeFromEvent(event, args, scriptInfo);
            } else {
                PythonScriptInformation targetScript = allLoadedScripts.get(modID + ":" + scriptInfo.runEvent);
                runPythonCodeFromEvent(scriptInfo.runEvent, args, targetScript);
            }
        } else {
            Owocraft.getLogger().warning("Python script for event \"" + modID + ":" + event + "\" is not initialized!");
        }
    }

    private void runPythonCodeFromEvent(String event, PairedVariableArgument[] args, PythonScriptInformation scriptInfo) {
        currentTime = System.currentTimeMillis();

        if (scriptInfo.shouldFinish && allRunningScripts.containsKey(event) && !allRunningScripts.get(event).isEmpty())
            return;

        var pyScript = new Thread(() -> {
            try {
                PythonInterpreter interpreter = new PythonInterpreter();
                for (PairedVariableArgument arg : args) {
                    interpreter.set(arg.variableName(), arg.object());
                }
                interpreter.exec(scriptInfo.script);
            } catch (PyException pyException) {
                // TODO: proper logging through config
                if (FabricLoader.getInstance().isDevelopmentEnvironment()) {
                    pyException.printStackTrace();
                }
            } finally {
                if (allRunningScripts.containsKey(event))
                    allRunningScripts.get(event).remove(Thread.currentThread());
            }
        });

        if (!allRunningScripts.containsKey(event))
            allRunningScripts.put(event, new ArrayList<>());

        allRunningScripts.get(event).add(pyScript);

        pyScript.start();
    }
}

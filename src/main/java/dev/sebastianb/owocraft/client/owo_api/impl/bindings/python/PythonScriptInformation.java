package dev.sebastianb.owocraft.client.owo_api.impl.bindings.python;

import dev.isxander.yacl3.config.v2.api.SerialEntry;

public class PythonScriptInformation {

    public transient final String script;
    public transient final String eventName;

    @SerialEntry
    public String runEvent = "generic_event";
    @SerialEntry
    public boolean shouldFinish = false;


    public PythonScriptInformation(String script, String eventName) {
        this.script = script;
        this.eventName = eventName;
    }

    @Override
    public String toString() {
        return "PythonScriptInformation{" +
                ", eventName='" + eventName + '\'' +
                ", runEvent='" + runEvent + '\'' +
                ", shouldFinish=" + shouldFinish +
                "}\n";
    }

    @Override
    public int hashCode() {
        return eventName.hashCode();
    }
}

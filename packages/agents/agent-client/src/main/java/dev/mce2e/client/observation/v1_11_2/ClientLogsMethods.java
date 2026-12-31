package dev.mce2e.client.observation.v1_11_2;

class ClientLogsMethods {
    private static long timestamp(LogEvent event) {
        return event.getMillis();
    }
}

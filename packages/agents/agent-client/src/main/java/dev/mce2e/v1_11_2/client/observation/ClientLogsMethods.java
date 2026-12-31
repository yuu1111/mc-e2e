package dev.mce2e.v1_11_2.client.observation;

class ClientLogsMethods {
    private static long timestamp(LogEvent event) {
        return event.getMillis();
    }
}

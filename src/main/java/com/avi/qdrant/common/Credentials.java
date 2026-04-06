package com.avi.qdrant.common;

import com.fasterxml.jackson.annotation.JsonProperty;

public class Credentials {

    private OpenAI openai;

    public OpenAI getOpenai() {
        return openai;
    }

    public void setOpenai(OpenAI openai) {
        this.openai = openai;
    }

    public static class OpenAI {
        @JsonProperty("api_key")
        private String apiKey;

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }
    }

    public static class Qdrant {
        @JsonProperty("host")
        public String host;

        @JsonProperty("port")
        public int port;

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }
    }
}

package org.crackHash.manager.front_dto;

import java.util.Objects;

public class HashRequest {
    public String hash;
    public Integer maxLength;

    public String getHash() {
        return this.hash;
    }

    public void setHash(String hash) {
        this.hash = hash;
    }

    public Integer getMaxLength() {
        return maxLength;
    }

    public void setMaxLength(Integer maxLength) {
        this.maxLength = maxLength;
    }

    @Override
    public String toString() {
        return hash + "\\" + maxLength;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        HashRequest request = (HashRequest) o;
        return Objects.equals(hash, request.hash) && Objects.equals(maxLength, request.maxLength);
    }

    @Override
    public int hashCode() {
        return Objects.hash(hash, maxLength);
    }
    public HashRequest() {}
}

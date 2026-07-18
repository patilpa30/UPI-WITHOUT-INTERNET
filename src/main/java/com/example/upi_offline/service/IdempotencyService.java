package com.example.upi_offline.service;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
/**
 * In-memory idempotency cache. In production this would be Redis with SETNX +
 * TTL — exactly the same semantics, just distributed across instances.
 *
 * The contract:
 *   - claim(hash) returns true on first call, false on every call after that
 *     (within the TTL window)
 *   - the operation is atomic — even if 100 threads call claim(hash) at the
 *     same instant, exactly one returns true
 *
 * This is what kills the "three bridges deliver simultaneously" problem.
 * ConcurrentHashMap.putIfAbsent is the JVM-local equivalent of Redis SETNX.
 */

//Normal Hashmap is not suitable for multithreading or we can say it is not safe .. So we use ConcurrenthashMap

@Service
public class IdempotencyService {

    private final Map<String , Instant> seen = new ConcurrentHashMap<>();

    @Value("${upi.mesh.idempotency-ttl-seconds:86400}")
    private long ttlSeconds;

    public boolean claim(String packethash){
        Instant now = Instant.now();
        Instant prev = seen.putIfAbsent(packethash,now); //if not present tohhashmap pe put hojayega and prev = null and if present value in hashmap then it return the value ...
        return prev == null;
    }

    @Scheduled(fixedDelay = 60_000)


    public void evictExpired(){
        Instant cutoff = Instant.now().minusSeconds(ttlSeconds);
        seen.entrySet().removeIf(e -> e.getValue().isBefore(cutoff));

    }

    public void clear(){
        seen.clear();
    }




}

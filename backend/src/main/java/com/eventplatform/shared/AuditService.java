package com.eventplatform.shared;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AuditService {

    private final JdbcClient jdbc;

    public AuditService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void record(AuthUser actor, String action, String entityType, String entityId, String summary, String metadataJson) {
        String safeMetadata = (metadataJson == null || metadataJson.isBlank()) ? "{}" : metadataJson;
        String role = actor != null ? String.join(",", actor.roles()) : "SYSTEM";
        jdbc.sql("""
                INSERT INTO audit_logs (actor_id, actor_email, actor_role, action, entity_type, entity_id, summary, metadata)
                VALUES (:actorId, :actorEmail, :actorRole, :action, :entityType, :entityId, :summary, CAST(:metadata AS jsonb))
                """)
                .param("actorId", actor != null ? actor.userId() : null)
                .param("actorEmail", actor != null ? actor.email() : "system")
                .param("actorRole", role)
                .param("action", action)
                .param("entityType", entityType)
                .param("entityId", entityId)
                .param("summary", summary)
                .param("metadata", safeMetadata)
                .update();
    }

    public void recordSystem(String action, String entityType, UUID entityId, String summary) {
        record(null, action, entityType, entityId != null ? entityId.toString() : null, summary, "{}");
    }
}

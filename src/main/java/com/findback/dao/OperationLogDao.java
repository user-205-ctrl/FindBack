package com.findback.dao;

import com.findback.model.OperationLog;
import com.findback.model.AuditEntry;
import com.findback.model.DateRange;

import java.sql.Connection;
import java.util.List;

public interface OperationLogDao {
    long insert(OperationLog log);

    long insert(Connection connection, OperationLog log);

    List<OperationLog> findAll();

    List<OperationLog> findByOperatorId(long operatorId);
    QueryRows<AuditEntry> search(AuditEntry.Type type, String operator, DateRange range, long offset, int limit);
    List<AuditEntry> findItemReviews(long itemId);
}

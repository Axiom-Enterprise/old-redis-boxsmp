package com.boxsmp.persistence;

import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.persistence.mongo.MongoBoxRepository;
import com.boxsmp.persistence.sql.HikariProvider;
import com.boxsmp.persistence.sql.JdbcBoxRepository;
import com.boxsmp.persistence.sql.SqlDialect;

import java.util.concurrent.Executor;

public final class RepositoryFactory {

    private RepositoryFactory() {
    }

    public static BoxRepository create(StorageSettings settings, Executor executor) {
        StorageType type = settings.type();
        if (type.isSql()) {
            SqlDialect dialect = SqlDialect.from(type);
            return new JdbcBoxRepository(HikariProvider.create(dialect, settings), dialect, executor);
        }
        return new MongoBoxRepository(settings.mongoUri(), settings.database(),
                settings.mongoCollection(), executor);
    }
}

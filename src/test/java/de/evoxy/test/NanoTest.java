package de.evoxy.test;

import de.evoxy.nanosql.NanoConfig;
import de.evoxy.nanosql.NanoSql;
import de.evoxy.nanosql.datastore.NanoDatastore;
import de.evoxy.nanosql.update.UpdateOperators;
import de.evoxy.test.user.User;

import java.util.UUID;

public class NanoTest {

    public static void main(String[] args) {
        NanoConfig config = new NanoConfig()
                .address("77.90.15.251", 6782, "nanosql")
                .auth("root", "h7i2pffi7DpFSNai")
                .poolSettings(150, 10000)
                .cache(true);

        NanoDatastore datastore = NanoSql.createDatastore(config);

        datastore.ensurePackage("de.evoxy.test.user");



    }

}

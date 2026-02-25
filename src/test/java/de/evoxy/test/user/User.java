package de.evoxy.test.user;

import de.evoxy.nanosql.annotations.Column;
import de.evoxy.nanosql.annotations.Id;
import de.evoxy.nanosql.annotations.Table;

@Table(name = "users")
public class User {

    @Id
    public long id;

    @Column(name = "username", length = 50, unique = true, nullable = false)
    public String user;

    @Column(nullable = false)
    public String password;

    public int money;

}

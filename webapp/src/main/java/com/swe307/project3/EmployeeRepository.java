package com.swe307.project3;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Personel ve departman bilgileri MySQL'den okunur.
 * Sonuclar Redis'te onbelleklenir: ayni sorgu tekrar gelince MySQL'e gidilmez.
 * (Log'da "[MySQL] okundu" satiri sadece Redis'te yokken gorunur.)
 */
@Repository
public class EmployeeRepository {

    private static final Logger log = LoggerFactory.getLogger(EmployeeRepository.class);

    private static final String BASE_SQL = """
            SELECT e.empno, e.ename, e.job, m.ename AS mgr_name, e.sal, e.comm,
                   e.deptno, d.dname, e.img
            FROM emp e
            LEFT JOIN emp  m ON e.mgr = m.empno
            JOIN      dept d ON e.deptno = d.deptno
            """;

    private static final RowMapper<Employee> MAPPER = (rs, i) -> new Employee(
            rs.getInt("empno"),
            rs.getString("ename"),
            rs.getString("job"),
            rs.getString("mgr_name"),
            rs.getBigDecimal("sal"),
            rs.getBigDecimal("comm"),
            rs.getInt("deptno"),
            rs.getString("dname"),
            rs.getString("img"));

    private final JdbcTemplate jdbc;

    public EmployeeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Cacheable("employees")
    public List<Employee> findAll() {
        log.info("[MySQL] okundu: tum personel (Redis'te yoktu)");
        return jdbc.query(BASE_SQL + " ORDER BY e.empno", MAPPER);
    }

    @Cacheable(value = "employeesByName", key = "#name.trim().toUpperCase()")
    public List<Employee> findByName(String name) {
        log.info("[MySQL] okundu: isim aramasi '{}' (Redis'te yoktu)", name);
        return jdbc.query(BASE_SQL + " WHERE UPPER(e.ename) LIKE ? ORDER BY e.empno",
                MAPPER, "%" + name.trim().toUpperCase() + "%");
    }

    @Cacheable(value = "employee", unless = "#result == null")
    public Employee findById(int empno) {
        log.info("[MySQL] okundu: personel {} (Redis'te yoktu)", empno);
        return jdbc.query(BASE_SQL + " WHERE e.empno = ?", MAPPER, empno).stream().findFirst().orElse(null);
    }
}

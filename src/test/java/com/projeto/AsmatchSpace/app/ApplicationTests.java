package com.projeto.AsmatchSpace.app;

import com.projeto.AsmatchSpace.app.Integracao.ServidorDeTeste;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ApplicationTests extends ServidorDeTeste {

	@Test
	void sobeComTodasAsMigrationsEmUmBancoVazio() throws Exception {
		int arquivos = new org.springframework.core.io.support.PathMatchingResourcePatternResolver()
				.getResources("classpath:db/migration/V*.sql").length;
		assertEquals(arquivos, banco.queryForObject(
				"SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class));
	}

}

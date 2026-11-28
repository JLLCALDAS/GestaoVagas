package br.com.jllcaldas.gestao_vagas.frontend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class FrontendApplicationTests {

	@Test
	void rendersAccountForms(@Autowired WebApplicationContext context) throws Exception {
		var mvc = MockMvcBuilders.webAppContextSetup(context).build();

		for (String account : new String[]{"candidate", "company"}) {
			mvc.perform(get("/" + account + "/login"))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("action=\"/" + account + "/login\"")));
			mvc.perform(get("/" + account + "/register"))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("action=\"/" + account + "/register\"")));
			mvc.perform(get("/" + account + "/area"))
					.andExpect(status().is3xxRedirection());
		}
	}

}

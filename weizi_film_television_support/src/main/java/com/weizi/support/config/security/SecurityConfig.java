package com.weizi.support.config.security;

import com.alibaba.fastjson2.JSONObject;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.utils.JwtUtils;
import com.weizi.support.filter.JwtAuthticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.Collections;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // 引入AdminDetailsService
    private final AdminDetailsService adminDetailsService;

    private final JwtAuthticationFilter jwtAuthticationFilter;

    private final JwtUtils jwtUtils;

    public SecurityConfig(AdminDetailsService adminDetailsService, JwtAuthticationFilter jwtAuthticationFilter, JwtUtils jwtUtils) {
        this.adminDetailsService = adminDetailsService;
        this.jwtAuthticationFilter = jwtAuthticationFilter;
        this.jwtUtils = jwtUtils;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        // 禁用csrf
        http.csrf(AbstractHttpConfigurer::disable);
        // 配置拦截策略
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/health", "/ready").permitAll() // 健康检查探针（存活/就绪），供运维与自检脚本使用
                .requestMatchers("/admin/auth/login").permitAll()
                .requestMatchers("/admin/movie/get/**").permitAll() // 这个路由是为了配合电影播放设置的，请求方面使用
                .requestMatchers("/admin/movie/getDetail").permitAll() // 影片详情（只读）：供前台详情页展示主海报/图集/类型/演员/评分
                // 前台剧集展示所需查询接口（仅只读，不允许写操作）；写接口仍受认证保护
                .requestMatchers("/admin/content/getDetail").permitAll()
                .requestMatchers("/admin/content/frontend/list").permitAll()
                .requestMatchers("/admin/content/episode/list").permitAll()
                .requestMatchers("/admin/content/episode/getDetail").permitAll()
                .requestMatchers("/admin/media-meta/subtitle/vtt/**").permitAll() // 字幕track请求无法携带自定义header，交由控制器token校验
                .requestMatchers("/admin/media-meta/subtitle/file/**").permitAll() // 图片字幕等原文件代理
                .requestMatchers("/admin/admin/avatar").permitAll()
                .requestMatchers("/admin/transcode/ws").permitAll()
                .requestMatchers("/admin/notification/ws").permitAll()
                .requestMatchers("/api/admin/notification/ws").permitAll()
                .requestMatchers("/user/**").permitAll()
                .anyRequest().authenticated());
        // 开启form认证
        http.formLogin(Customizer.withDefaults());
        // 配置跨域
        http.cors(cors -> cors.configurationSource(configurationSource()));
        // 配置过滤器
        http.addFilterBefore(jwtAuthticationFilter, UsernamePasswordAuthenticationFilter.class);

        http.exceptionHandling(exceptionHandling -> exceptionHandling
                .authenticationEntryPoint(this::onAuthenticationFailure));
        http.logout(logout -> logout
                        .logoutUrl("/admin/auth/logout") // 指定注销 URL
                        .logoutSuccessHandler(this::onLogoutSuccess)); // 指定注销成功处理器
        return http.build();
    }



    // 创建AuthenticationManager
    @Bean
    public AuthenticationManager adminAuthenticationManager() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setPasswordEncoder(passwordEncoder());
        provider.setUserDetailsService(adminDetailsService);
        return new ProviderManager(provider);
    }

    // 配置密码编码器
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 配置跨域，允许跨域 配置CorsConfigurationSource
    public CorsConfigurationSource configurationSource() {
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedMethods(Collections.singletonList("*"));
        corsConfiguration.setAllowedHeaders(Collections.singletonList("*"));
        corsConfiguration.setAllowedOrigins(Collections.singletonList("*"));

        // 创建 CorsConfigurationSource对象
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration);
        return source;
    }

    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSONObject.toJSONString(WeiZiResult.error(HttpServletResponse.SC_FORBIDDEN, "请重新登录！")));
    }

    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication) throws IOException {
        // 例如，清除 session
        request.getSession().invalidate();
        // 通过jwt加密过的
        String token = request.getHeader("Weizi-Authorization");
        // 调用清除 token 的方法
        jwtUtils.clearToken(token);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(JSONObject.toJSONString(WeiZiResult.success()));
    }

}

package com.atguigu.lease.common.utils;

import com.atguigu.lease.common.exception.LeaseException;
import com.atguigu.lease.common.result.ResultCodeEnum;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;

/**
 * @author Zenia
 * @date 2025/9/30 19:51
 */
public class JwtUtil {
    private static long tokenExpire = 60 * 60 * 1000L;
    private static SecretKey tokenSignKey= Keys.hmacShaKeyFor("M0PKKI6pYGVWWfDZw90a0lTpGYX1d4AQ".getBytes());

    public static String createToken(Long userId,String username) {
        String token = Jwts.builder()
                .setSubject("USER_INFO")
                .setExpiration(new java.util.Date(System.currentTimeMillis() + tokenExpire))
                .claim("userId", userId)
                .claim("username", username)
                .compressWith(io.jsonwebtoken.CompressionCodecs.GZIP)
                .signWith(tokenSignKey, SignatureAlgorithm.HS256) // 使用HS256算法和密钥进行签名
                .compact();
        return token;
    }

    public static Claims parseToken(String token) {
        try{
            Jws<Claims> claimsJws= Jwts.parser()
                    .setSigningKey(tokenSignKey)
                    .build()
                    .parseClaimsJws(token);
            return claimsJws.getBody();
        }catch (ExpiredJwtException e) {
            throw new LeaseException(ResultCodeEnum.TOKEN_EXPIRED);
        } catch (JwtException e) {
            throw new LeaseException(ResultCodeEnum.TOKEN_INVALID);
        }
    }

}

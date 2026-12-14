package com.example.project.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.project.user.model.SysUser;
import org.apache.ibatis.annotations.Mapper;

// 继承 BaseMapper 即拥有单表增删改查，无需写 SQL
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}

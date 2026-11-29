package com.weizi.common.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.weizi.common.constants.HttpStatus;
import com.weizi.common.domain.dto.AdminDTO;
import com.weizi.common.domain.dto.pageParam.AdminParamDTO;
import com.weizi.common.domain.po.AdminPO;
import com.weizi.common.domain.vo.AdminInfoVO;
import com.weizi.common.domain.vo.list.AdminVO;
import com.weizi.common.domain.vo.list.RoleTagVO;
import com.weizi.common.exception.ServiceException;
import com.weizi.common.mapper.AdminMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.AdminService;
import com.weizi.common.utils.PageParamUtil;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.utils.redis.AdminTreeService;
import com.weizi.common.utils.redis.RoleTreeService;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminServiceImpl extends ServiceImpl<AdminMapper, AdminPO> implements AdminService {

    private final RoleTreeService roleTreeService;
    private final AdminMapper adminMapper;
    private final AdminTreeService adminTreeService;
    private final ImageUtils imageUtils;
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AdminServiceImpl(AdminMapper adminMapper, AdminTreeService adminTreeService, ImageUtils imageUtils, RoleTreeService roleTreeService) {
        this.adminMapper = adminMapper;
        this.adminTreeService = adminTreeService;
        this.imageUtils = imageUtils;
        this.roleTreeService = roleTreeService;
    }

    @Override
    public AdminInfoVO searchAdminInfo() {
        Long adminId = WeiZiSecurityUtil.getAdminId();
        AdminPO adminPO = adminMapper.selectById(adminId);
        if (ObjectUtil.isNull(adminPO)) {
            throw new ServiceException(HttpStatus.FORBIDDEN, "");
        }

        AdminInfoVO adminInfoVO = new AdminInfoVO();
        BeanUtil.copyProperties(adminPO, adminInfoVO);
        if (ObjectUtil.isNotNull(adminInfoVO.getAvatar())) {
            adminInfoVO.setAvatar(imageUtils.getAdminAvatarUrl(adminInfoVO.getAvatar()));
        }
        return adminInfoVO;
    }

    @Override
    public WeiZiPageResult<AdminVO> selectList(AdminParamDTO adminParamDto) {
        // 归一 pageNum/pageSize，避免 pageNum=0 算出负数 LIMIT 导致 SQL 报错 500
        Long pageNum = PageParamUtil.offset(adminParamDto.getPageNum(), adminParamDto.getPageSize());
        Long pageSize = PageParamUtil.normalizePageSize(adminParamDto.getPageSize());
        int total = baseMapper.countTotal(
                WeiZiSecurityUtil.getAdminId(),
                adminParamDto.getUsername(),
                adminParamDto.getNickname(),
                adminParamDto.getEmail(),
                adminParamDto.getMobile()
        );
        if (total == 0) return new WeiZiPageResult<>(null, 0);

        List<AdminVO> records = baseMapper.selectAdminPage(
                WeiZiSecurityUtil.getAdminId(),
                adminParamDto.getUsername(),
                adminParamDto.getNickname(),
                adminParamDto.getEmail(),
                adminParamDto.getMobile(),
                pageNum,
                pageSize
        );

        records.forEach(entity -> {
            if (ObjectUtil.isNotNull(entity.getAvatar())) {
                entity.setAvatar(imageUtils.getAdminAvatarUrl(entity.getAvatar()));
            }
        });
        return new WeiZiPageResult<>(records, total);
    }

    @Override
    public AdminDTO searchAdminById(Long adminId) {
        AdminDTO adminDTO = baseMapper.searchAdminById(adminId);
        if (ObjectUtil.isNull(adminDTO)) return null;
        if (ObjectUtil.isNotNull(adminDTO.getAvatar())) {
            adminDTO.setAvatar(imageUtils.getAdminAvatarUrl(adminDTO.getAvatar()));
        }
        return adminDTO;
    }

    @Override
    public WeiZiResult saveAdmin(AdminDTO adminDTO) {
        adminDTO.setPassword(encoder.encode(adminDTO.getPassword()));
        AdminPO adminPO = new AdminPO();
        BeanUtil.copyProperties(adminDTO, adminPO);
        if (baseMapper.insert(adminPO) > 0) {
            adminTreeService.addAdmin(adminPO.getParentAdminId(), adminPO.getAdminId());
            return WeiZiResult.success();
        }
        return WeiZiResult.error();
    }

    @Override
    public WeiZiResult updateAdmin(AdminDTO adminDTO) {
        adminDTO.setPassword(null);
        AdminPO adminPO = new AdminPO();
        BeanUtil.copyProperties(adminDTO, adminPO);
        if (baseMapper.updateById(adminPO) > 0 && baseMapper.deleteAdminToRoleIdList(adminDTO.getAdminId()) >= 0) {
            if (ObjectUtil.isNotEmpty(adminDTO.getRoleIdList()))
                baseMapper.insertAdminToRoleIdList(adminDTO.getAdminId(), adminDTO.getRoleIdList());
            // 有修改的话直接更新树就好了
            roleTreeService.refreshRoleTree();
            return WeiZiResult.success();
        }
        return WeiZiResult.error();
    }

    @Override
    public WeiZiResult updateAdminStatus(Long adminId, Boolean status) {
        AdminPO adminPO = new AdminPO();
        adminPO.setAdminId(adminId);
        adminPO.setStatus(status);
        return baseMapper.updateById(adminPO) > 0 ? WeiZiResult.success() : WeiZiResult.error();
    }

    @Override
    public WeiZiResult updateSelfProfile(AdminDTO adminDTO) {
        AdminPO adminPO = new AdminPO();
        adminPO.setAdminId(WeiZiSecurityUtil.getAdminId());
        adminPO.setNickname(adminDTO.getNickname());
        adminPO.setEmail(adminDTO.getEmail());
        adminPO.setMobile(adminDTO.getMobile());
        return baseMapper.updateById(adminPO) > 0 ? WeiZiResult.success() : WeiZiResult.error();
    }

    @Override
    public String searchAdminAvatarById(Long adminId) {
        return baseMapper.searchAdminAvatarById(adminId);
    }

    @Override
    public WeiZiResult deleteByAdminId(Long adminId) {
        if (baseMapper.deleteById(adminId) >= 0) {
            adminTreeService.deleteAdmin(adminId);
            return WeiZiResult.success();
        }
        return WeiZiResult.error();
    }

    @Override
    public boolean updateAdminAvatar(String imageFileName, Long adminId) {
        return baseMapper.updateAdminAvatar(imageFileName, adminId) >= 0;
    }

    @Override
    public List<RoleTagVO> getRoleTagList() {
        if (WeiZiSecurityUtil.isSuperAdmin()) return baseMapper.getAllRoleTagList();
        return baseMapper.getRoleTagList(WeiZiSecurityUtil.getRoleIdList());
    }

    @Override
    public AdminPO selectById(Long adminId) {
        return baseMapper.selectById(adminId);
    }
}

package com.dyuloon.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dyuloon.entity.SalesRecord;
import com.dyuloon.entity.SalesRecordEntity.*;
import com.dyuloon.entity.StockGoods;
import com.dyuloon.entity.StoreStoremanage;
import com.dyuloon.entity.User;
import com.dyuloon.from.SearchForm;
import com.dyuloon.mapper.SalesRecordMapper;
import com.dyuloon.mapper.StockGoodsMapper;
import com.dyuloon.mapper.StoreStoremanageMapper;
import com.dyuloon.mapper.UserMapper;
import com.dyuloon.service.SalesRecordService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.dyuloon.util.PageVOUtil;
import com.dyuloon.util.ResultVOUtil;
import com.dyuloon.vo.PageVO;
import com.dyuloon.vo.ResultVO;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.util.Strings;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.*;

/**
 * 服务实现类
 */
@Service
public class SalesRecordServiceImpl extends ServiceImpl<SalesRecordMapper, SalesRecord> implements SalesRecordService {

    private static final Logger log = LogManager.getLogger(SalesRecordServiceImpl.class);

    @Autowired
    private StockGoodsMapper stockGoodsMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private StoreStoremanageMapper storeStoremanageMapper;

    @Override
    public PageVO getScarceRecord(SearchForm searchForm) {
        Page storePage = new Page(searchForm.getPageNum(), searchForm.getPageSize());
        QueryWrapper<StockGoods> queryWrapper = new QueryWrapper<>();
        queryWrapper.like(Strings.isNotEmpty(searchForm.getValue()), searchForm.getKey(), searchForm.getValue());
        queryWrapper.le("goods_quantity", searchForm.getFlag());
        queryWrapper.orderByDesc("goods_id");
        this.stockGoodsMapper.selectPage(storePage, queryWrapper);
        PageVO pageVO = PageVOUtil.success(storePage.getRecords(), "查询成功！", storePage.getTotal(), storePage.getCurrent(), storePage.getSize());
        return pageVO;
    }

    // 新增
    @Override
    public ResultVO addScarceRecord(List<SalesRecord> salesRecord) {
        // 检查输入参数是否为空
        if (salesRecord == null || salesRecord.isEmpty()) {
            return ResultVOUtil.fail("添加失败，销售记录列表为空");
        }

        int save = 0;
        for (int i = 0; i < salesRecord.size(); i++) {
            // 检查当前索引的元素是否为null
            if (salesRecord.get(i) == null) {
                log.error("添加销售记录失败，第{}条记录为null", i);
                return ResultVOUtil.fail("添加失败，存在空记录");
            }

            // 存储
            save = save + this.baseMapper.insert(salesRecord.get(i));

            // 查货物
            StockGoods stockGoods = this.stockGoodsMapper.selectById(salesRecord.get(i).getRecordGoods());
            if (stockGoods == null) {
                log.error("添加销售记录失败，未找到货物ID: {}", salesRecord.get(i).getRecordGoods());
                return ResultVOUtil.fail("添加失败，货物不存在");
            }
            // 算剩余数量
            Integer oldOne = stockGoods.getGoodsQuantity();
            Integer newOne = Math.toIntExact(salesRecord.get(i).getRecordNum());
            Integer num = oldOne - newOne;
            LambdaUpdateWrapper<StockGoods> luw = new LambdaUpdateWrapper<>();
            luw.eq(StockGoods::getGoodsId, salesRecord.get(i).getRecordGoods());
            luw.set(StockGoods::getGoodsQuantity, num);
            this.stockGoodsMapper.update(null, luw);
        }
        ResultVO resultVO = save == salesRecord.size() ? ResultVOUtil.success(null, "添加成功！") : ResultVOUtil.fail("添加失败！");
        return resultVO;
    }


    // 更新
    @Override
    public ResultVO updateScarceRecord(SalesRecord salesRecord) {
        SalesRecord salesRecordOld = this.baseMapper.selectById(salesRecord.getRecordGoods());
        if (salesRecordOld == null) {
            return ResultVOUtil.fail("更新失败，记录不存在");
        }

        if (!salesRecordOld.getRecordGoods().equals(salesRecord.getRecordGoods())) {
            // 处理货物ID变更的逻辑（如果需要）
        }

        // 存储更新
        int update = this.baseMapper.updateById(salesRecord);
        ResultVO resultVO = update == 1 ? ResultVOUtil.success(null, "更新成功！") : ResultVOUtil.fail("更新失败！");
        return resultVO;
    }

    // 删全部
    @Override
    public ResultVO deleteAll(String id) {
        // 查删掉的集合
        LambdaQueryWrapper<SalesRecord> lqw = new LambdaQueryWrapper<>();
        lqw.eq(SalesRecord::getRecordOrder, id);
        List<SalesRecord> salesRecord = this.baseMapper.selectList(lqw);
        if (salesRecord.isEmpty()) {
            return ResultVOUtil.fail("删除失败，未找到对应订单记录");
        }

        for (SalesRecord record : salesRecord) {
            // 查货物
            StockGoods stockGoods = this.stockGoodsMapper.selectById(record.getRecordGoods());
            if (stockGoods == null) {
                log.error("删除销售记录失败，未找到货物ID: {}", record.getRecordGoods());
                return ResultVOUtil.fail("删除失败，货物不存在");
            }
            // 算剩余数量
            Integer oldOne = stockGoods.getGoodsQuantity();
            Integer newOne = Math.toIntExact(record.getRecordNum());
            Integer num = oldOne + newOne;
            LambdaUpdateWrapper<StockGoods> luw = new LambdaUpdateWrapper<>();
            luw.eq(StockGoods::getGoodsId, record.getRecordGoods());
            luw.set(StockGoods::getGoodsQuantity, num);
            this.stockGoodsMapper.update(null, luw);
        }

        // 最终删除
        LambdaQueryWrapper<SalesRecord> lqw2 = new LambdaQueryWrapper<>();
        lqw2.eq(SalesRecord::getRecordOrder, id);
        int remove = this.baseMapper.delete(lqw2);

        ResultVO resultVO = remove != 0 ? ResultVOUtil.success(null, "删除成功！") : ResultVOUtil.fail("删除失败！");
        return resultVO;
    }

    // 删单个
    @Override
    public ResultVO deleteScarceRecord(Integer id) {
        SalesRecord salesRecord = this.baseMapper.selectById(id);
        if (salesRecord == null) {
            return ResultVOUtil.fail("删除失败，记录不存在");
        }

        // 查货物
        StockGoods stockGoods = this.stockGoodsMapper.selectById(salesRecord.getRecordGoods());
        if (stockGoods == null) {
            log.error("删除销售记录失败，未找到货物ID: {}", salesRecord.getRecordGoods());
            return ResultVOUtil.fail("删除失败，货物不存在");
        }

        // 算剩余数量
        Integer oldOne = stockGoods.getGoodsQuantity();
        Integer newOne = Math.toIntExact(salesRecord.getRecordNum());
        Integer num = oldOne + newOne;
        LambdaUpdateWrapper<StockGoods> luw = new LambdaUpdateWrapper<>();
        luw.eq(StockGoods::getGoodsId, salesRecord.getRecordGoods());
        luw.set(StockGoods::getGoodsQuantity, num);
        this.stockGoodsMapper.update(null, luw);

        // 完成删除
        int remove = this.baseMapper.deleteById(id);
        ResultVO resultVO = remove != 0 ? ResultVOUtil.success(null, "删除成功！") : ResultVOUtil.fail("删除失败！");
        return resultVO;
    }

@Override
public PageVO getAllScarceRecord(SearchForm searchForm) {
    // 分页
    Page page = new Page(searchForm.getPageNum(), searchForm.getPageSize());
    // 查询一级菜单
    QueryWrapper<SalesRecord> qwOne = new QueryWrapper<>();
    // 查所有订单编号去重
    qwOne.select("Distinct record_order,record_salesperson,record_date");
    // 分页查询条件
    if (searchForm.getKey().equals("record_salesperson")) {
        qwOne.eq(searchForm.getKey(), searchForm.getValue());
    } else {
        qwOne.like(Strings.isNotEmpty(searchForm.getValue()), searchForm.getKey(), searchForm.getValue());
    }

    // 使用mapper查询
    Page<SalesRecord> oneList = this.baseMapper.selectPage(page, qwOne);

    // 查询二级菜单
    List<SalesRecord> twoList = baseMapper.selectList(null);
    // 处理可能的null值，若为null则初始化为空列表
    if (twoList == null) {
        twoList = new ArrayList<>();
    }

    // 创建集合储存最终封装数据
    List<OneSalesRecordList> finalList = new ArrayList<>();

    // 在遍历销售记录前，添加对 oneList 的空值检查
    if (oneList != null && oneList.getRecords() != null) {
        // 封装一级菜单
        for (SalesRecord salesRecord : oneList.getRecords()) {
            if (salesRecord != null) { // 添加对 salesRecord 的空值检查
                // 放入值
                OneSalesRecordList oneSalesRecordList = new OneSalesRecordList();

                // 查售货员名字 - 修复空指针核心逻辑
                Long salespersonId = salesRecord.getRecordSalesperson();
                String salespersonName = "未知用户";
                if (salespersonId != null) {
                    LambdaQueryWrapper<User> lqw = new LambdaQueryWrapper<>();
                    lqw.eq(User::getUserId, salespersonId);
                    User user = this.userMapper.selectOne(lqw);

                    if (user != null) {
                        salespersonName = user.getUserName();
                    }
                }

                oneSalesRecordList.setRecordSalesperson(salespersonName);
                oneSalesRecordList.setRecordOrder(salesRecord.getRecordOrder());
                oneSalesRecordList.setRecordDate(salesRecord.getRecordDate());
                finalList.add(oneSalesRecordList);

                // 封装二级菜单
                List<TwoSalesRecordList> twoSalesRecordLists = new ArrayList<>();
                for (int m = 0; m < twoList.size(); m++) {
                    SalesRecord salesRecord1 = twoList.get(m);
                    if (salesRecord1 != null &&
                            salesRecord.getRecordOrder() != null &&
                            salesRecord.getRecordOrder().equals(salesRecord1.getRecordOrder())) {
                        TwoSalesRecordList twoSalesRecordList = new TwoSalesRecordList();
                        BeanUtils.copyProperties(salesRecord1, twoSalesRecordList);
                        twoSalesRecordLists.add(twoSalesRecordList);
                    }
                }
                oneSalesRecordList.setChildren(twoSalesRecordLists);
            }
        }
    }

    // 改分页输出的data
    page.setRecords(finalList);
    PageVO pageVO = PageVOUtil.success(page.getRecords(), "查询成功！", page.getTotal(), page.getCurrent(), page.getSize());
    return pageVO;
}





    // 格式化今年的数据
    @Override
    public ResultVO getFormatYear(Integer id) {
        List<ShowMonthData> showMonthDataList = new ArrayList<>();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));

        for (int i = 1; i <= 12; i++) {
            ShowMonthData showMonthData = new ShowMonthData();
            QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
            qw.lambda().eq(SalesRecord::getRecordSalesperson, id);

            String monthStr = i >= 10 ? year + "-" + i : year + "-0" + i;
            qw.lambda().like(SalesRecord::getRecordDate, monthStr);

            List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);
            Integer sumPrice = 0;
            for (SalesRecord record : salesRecordList) {
                sumPrice += record.getRecordPrice().intValue();
            }
            showMonthData.setName(monthStr);
            showMonthData.setValue(sumPrice);
            showMonthDataList.add(showMonthData);
        }
        return ResultVOUtil.successVisualization(showMonthDataList, "查询成功！");
    }

    // 格式化一个月的每一天
    @Override
    public ResultVO getFormatDay(ShowDayDataParameter showDayDataParameter) {
        ShowDayData showDayData = new ShowDayData();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));
        Integer month = showDayDataParameter.getId() + 1;
        String nowStr = month < 10 ? year + "-0" + month : year + "-" + month;

        QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
        qw.lambda().like(SalesRecord::getRecordDate, nowStr)
                .eq(SalesRecord::getRecordSalesperson, showDayDataParameter.getUserId())
                .orderByAsc(SalesRecord::getRecordId);
        List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);
        List<String> nowDay = new ArrayList<>();
        List<Integer> nowValue = new ArrayList<>();

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        for (SalesRecord record : salesRecordList) {
            Date nowDate = record.getRecordDate();
            if (nowDate == null) continue;

            String nowDateStr = sdf.format(nowDate);
            Integer nowValueInt = record.getRecordPrice().intValue();

            int lastIndex = nowDay.size() - 1;
            if (lastIndex >= 0 && nowDay.get(lastIndex).equals(nowDateStr)) {
                nowValue.set(lastIndex, nowValue.get(lastIndex) + nowValueInt);
            } else {
                nowDay.add(nowDateStr);
                nowValue.add(nowValueInt);
            }
        }

        showDayData.setDay(nowDay);
        showDayData.setValue(nowValue);
        return ResultVOUtil.success(showDayData, "查询成功！");
    }

    // 上月各店铺销售额
    @Override
    public ResultVO getStoreOrders() {
        List<ShowMonthData> showMonthDataList = new ArrayList<>();
        Calendar date = Calendar.getInstance();
        date.add(Calendar.MONTH, -1); // 上月
        String year = String.valueOf(date.get(Calendar.YEAR));
        Integer month = date.get(Calendar.MONTH) + 1; // Calendar.MONTH从0开始
        String nowStr = month < 10 ? year + "-0" + month : year + "-" + month;

        List<StoreStoremanage> storeStoremanageList = this.storeStoremanageMapper.selectList(null);
        for (StoreStoremanage store : storeStoremanageList) {
            ShowMonthData showMonthData = new ShowMonthData();
            showMonthData.setName(store.getStoremanageName());

            LambdaQueryWrapper<User> lqwUser = new LambdaQueryWrapper<>();
            lqwUser.eq(User::getUserWorkstore, store.getStoremanageId());
            List<User> userList = this.userMapper.selectList(lqwUser);

            Integer salesRecordSum = 0;
            for (User user : userList) {
                LambdaQueryWrapper<SalesRecord> lqw = new LambdaQueryWrapper<>();
                lqw.eq(SalesRecord::getRecordSalesperson, user.getUserId())
                        .like(SalesRecord::getRecordDate, nowStr);

                List<SalesRecord> salesRecordList = this.baseMapper.selectList(lqw);
                for (SalesRecord record : salesRecordList) {
                    salesRecordSum += record.getRecordPrice().intValue();
                }
            }
            showMonthData.setValue(salesRecordSum);
            showMonthDataList.add(showMonthData);
        }
        return ResultVOUtil.success(showMonthDataList, "查询成功");
    }

    // 热销货物
    @Override
    public ResultVO getSellingGoods() {
        List<ShowMonthData> showMonthDataList = new ArrayList<>();
        QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
        qw.select("Distinct record_name");
        List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);

        for (SalesRecord record : salesRecordList) {
            ShowMonthData showMonthData = new ShowMonthData();
            showMonthData.setName(record.getRecordName());

            LambdaQueryWrapper<SalesRecord> lqw = new LambdaQueryWrapper<>();
            lqw.eq(SalesRecord::getRecordName, record.getRecordName());
            int goodNum = this.baseMapper.selectCount(lqw);
            showMonthData.setValue(goodNum);
            showMonthDataList.add(showMonthData);
        }

        // 排序
        showMonthDataList.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));

        // 取前6条
        int endIndex = Math.min(6, showMonthDataList.size());
        return ResultVOUtil.success(showMonthDataList.subList(0, endIndex), "查询成功");
    }

    // 新增销售趋势
    @Override
    public ResultVO getSaleTrend() {
        List<List<Object>> finalList = new ArrayList<>();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));

        for (int i = 1; i <= 12; i++) {
            List<Object> insideList = new ArrayList<>();
            String monthStr = i >= 10 ? year + "-" + i : year + "-0" + i;

            QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
            qw.lambda().like(SalesRecord::getRecordDate, monthStr);
            List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);

            Integer sumPrice = 0;
            for (SalesRecord record : salesRecordList) {
                sumPrice += record.getRecordPrice().intValue();
            }

            insideList.add(monthStr);
            insideList.add(sumPrice);
            finalList.add(insideList);
        }
        return ResultVOUtil.success(finalList, "查询成功");
    }

    // 今年总销售额
    @Override
    public ResultVO getNowtotalSales() {
        long totalSales = 0;
        List<SalesRecord> salesRecordList = this.baseMapper.selectList(null);
        for (SalesRecord record : salesRecordList) {
            totalSales += record.getRecordPrice().intValue();
        }
        return ResultVOUtil.success(totalSales, "查询成功");
    }

    // 年销售总额统计
    @Override
    public ResultVO getNowAlltotalSales() {
        ShowDayData showDayData = new ShowDayData();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));

        QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
        qw.lambda().like(SalesRecord::getRecordDate, year)
                .orderByAsc(SalesRecord::getRecordId);
        List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);
        List<String> nowDay = new ArrayList<>();
        List<Integer> nowValue = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM");

        for (SalesRecord record : salesRecordList) {
            Date nowDate = record.getRecordDate();
            if (nowDate == null) continue;

            String nowDateStr = sdf.format(nowDate);
            Integer nowValueInt = record.getRecordPrice().intValue();

            int lastIndex = nowDay.size() - 1;
            if (lastIndex >= 0 && nowDay.get(lastIndex).equals(nowDateStr)) {
                nowValue.set(lastIndex, nowValue.get(lastIndex) + nowValueInt);
            } else {
                nowDay.add(nowDateStr);
                nowValue.add(nowValueInt);
            }
        }

        showDayData.setDay(nowDay);
        showDayData.setValue(nowValue);
        return ResultVOUtil.success(showDayData, "查询成功！");
    }

    // 上月各店铺销售单数
    @Override
    public ResultVO getSalesOrders() {
        List<ShowMonthData> showMonthDataList = new ArrayList<>();
        Calendar date = Calendar.getInstance();
        date.add(Calendar.MONTH, -1); // 上月
        String year = String.valueOf(date.get(Calendar.YEAR));
        Integer month = date.get(Calendar.MONTH) + 1;
        String nowStr = month < 10 ? year + "-0" + month : year + "-" + month;

        List<StoreStoremanage> storeStoremanageList = this.storeStoremanageMapper.selectList(null);
        for (StoreStoremanage store : storeStoremanageList) {
            ShowMonthData showMonthData = new ShowMonthData();
            showMonthData.setName(store.getStoremanageName());

            LambdaQueryWrapper<User> lqwUser = new LambdaQueryWrapper<>();
            lqwUser.eq(User::getUserWorkstore, store.getStoremanageId());
            List<User> userList = this.userMapper.selectList(lqwUser);

            Integer salesRecordSum = 0;
            for (User user : userList) {
                QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
                qw.select("Distinct record_order")
                        .lambda().like(SalesRecord::getRecordDate, nowStr)
                        .eq(SalesRecord::getRecordSalesperson, user.getUserId());

                salesRecordSum += this.baseMapper.selectCount(qw);
            }
            showMonthData.setValue(salesRecordSum);
            showMonthDataList.add(showMonthData);
        }
        return ResultVOUtil.success(showMonthDataList, "查询成功");
    }

    // 获取员工
    @Override
    public ResultVO getObtainEmployees() {
        List<ShowObtainEmployeesOne> showObtainEmployeesOneList = new ArrayList<>();
        List<StoreStoremanage> storeStoremanageList = this.storeStoremanageMapper.selectList(null);

        for (StoreStoremanage store : storeStoremanageList) {
            ShowObtainEmployeesOne showObtainEmployeesOne = new ShowObtainEmployeesOne();
            showObtainEmployeesOne.setStoremanageId(store.getStoremanageId());
            showObtainEmployeesOne.setStoremanageName(store.getStoremanageName());

            QueryWrapper<User> qw = new QueryWrapper<>();
            qw.lambda().eq(User::getUserWorkstore, store.getStoremanageId());
            List<User> userList = this.userMapper.selectList(qw);

            List<ShowObtainEmployeesTwo> showObtainEmployeesTwoList = new ArrayList<>();
            for (User user : userList) {
                ShowObtainEmployeesTwo showObtainEmployeesTwo = new ShowObtainEmployeesTwo();
                showObtainEmployeesTwo.setUserId(user.getUserId());
                showObtainEmployeesTwo.setUserName(user.getUserName());
                showObtainEmployeesTwoList.add(showObtainEmployeesTwo);
            }

            showObtainEmployeesOne.setChildren(showObtainEmployeesTwoList);
            showObtainEmployeesOneList.add(showObtainEmployeesOne);
        }
        return ResultVOUtil.success(showObtainEmployeesOneList, "查询成功");
    }

    // 上月员工销售数据
    @Override
    public ResultVO getEmployeeData() {
        List<UserList> userLists = new ArrayList<>();
        QueryWrapper<User> qw = new QueryWrapper<>();
        qw.lambda().isNotNull(User::getUserWorkstore);
        List<User> userList = this.userMapper.selectList(qw);

        for (User user : userList) {
            UserList userListObj = new UserList();
            userListObj.setName(user.getUserName());

            QueryWrapper<SalesRecord> qwSR = new QueryWrapper<>();
            qwSR.lambda().eq(SalesRecord::getRecordSalesperson, user.getUserId());
            List<SalesRecord> salesRecordList = this.baseMapper.selectList(qwSR);

            Integer sum = 0;
            for (SalesRecord record : salesRecordList) {
                sum += record.getRecordPrice().intValue();
            }
            userListObj.setValue(sum);
            userLists.add(userListObj);
        }
        return ResultVOUtil.success(userLists, "查询成功");
    }

    // 员工当年销售额
    @Override
    public ResultVO getRevenueEmployees(Integer id) {
        ShowDayData showDayData = new ShowDayData();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));

        QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
        qw.lambda().like(SalesRecord::getRecordDate, year)
                .eq(SalesRecord::getRecordSalesperson, id)
                .orderByAsc(SalesRecord::getRecordId);
        List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);
        List<String> nowDay = new ArrayList<>();
        List<Integer> nowValue = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM");

        for (SalesRecord record : salesRecordList) {
            Date nowDate = record.getRecordDate();
            if (nowDate == null) continue;

            String nowDateStr = sdf.format(nowDate);
            Integer nowValueInt = record.getRecordPrice().intValue();

            int lastIndex = nowDay.size() - 1;
            if (lastIndex >= 0 && nowDay.get(lastIndex).equals(nowDateStr)) {
                nowValue.set(lastIndex, nowValue.get(lastIndex) + nowValueInt);
            } else {
                nowDay.add(nowDateStr);
                nowValue.add(nowValueInt);
            }
        }

        showDayData.setDay(nowDay);
        showDayData.setValue(nowValue);
        return ResultVOUtil.success(showDayData, "查询成功！");
    }

    // 员工新增销售额趋势
    @Override
    public ResultVO getSalesTrends(Integer id) {
        List<List<Object>> finalList = new ArrayList<>();
        Calendar date = Calendar.getInstance();
        String year = String.valueOf(date.get(Calendar.YEAR));

        for (int i = 1; i <= 12; i++) {
            List<Object> insideList = new ArrayList<>();
            String monthStr = i >= 10 ? year + "-" + i : year + "-0" + i;

            QueryWrapper<SalesRecord> qw = new QueryWrapper<>();
            qw.lambda().eq(SalesRecord::getRecordSalesperson, id)
                    .like(SalesRecord::getRecordDate, monthStr);

            List<SalesRecord> salesRecordList = this.baseMapper.selectList(qw);
            Integer sumPrice = 0;
            for (SalesRecord record : salesRecordList) {
                sumPrice += record.getRecordPrice().intValue();
            }

            insideList.add(monthStr);
            insideList.add(sumPrice);
            finalList.add(insideList);
        }
        return ResultVOUtil.success(finalList, "查询成功");
    }

    @Override
    public ResultVO getSalesRevenue(Integer id) {
        return null;
    }
}
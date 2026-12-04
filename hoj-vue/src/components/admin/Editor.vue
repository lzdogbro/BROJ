<template>
  <div class="mavonEditor">
    <v-md-editor
      ref="md"
      v-model="currentValue"
      :disabled-menus="[]"
      :toolbar="toolbar"
      left-toolbar="undo redo clear | h bold italic strikethrough quote | ul ol table hr | link image upload-file code | save"
      height="400px"
      @upload-image="handleUploadImage"
    />
    <!-- 在这里放一个隐藏的input，用来选择文件 -->
    <input
      ref="uploadInput"
      style="display: none"
      type="file"
      @change="uploadFileChange"
    />
  </div>
</template>
<script>
import { mapGetters } from 'vuex';
export default {
  name: 'Editor',
  props: {
    value: {
      type: String,
      default: '',
    },
    openHtml: {
      type: Boolean,
      default: true,
    },
  },
  data() {
    return {
      currentValue: this.value,
      img_file: {},
      toolbar: {},
    };
  },
  created() {
    // v-md-editor 自定义工具栏项：上传文件（插入 markdown 链接）
    this.toolbar = {
      'upload-file': {
        name: 'upload-file',
        icon: 'v-md-icon-img',
        title: this.$t('m.Upload_file'),
        action: () => {
          this.uploadFile();
        },
      },
    };
  },
  methods: {
    // v-md-editor 上传图片事件：event、insertImage、files
    handleUploadImage(event, insertImage, files) {
      if (!this.isAdminRole && !this.isGroupAdmin) {
        return;
      }
      const file = files[0];
      var formdata = new FormData();
      formdata.append('image', file);
      let gid = this.$route.params.groupID;
      if (gid != null && gid != undefined) {
        formdata.append('gid', gid);
      }
      //将下面上传接口替换为你自己的服务器接口
      this.$http({
        url: '/api/file/upload-md-img',
        method: 'post',
        data: formdata,
        headers: { 'Content-Type': 'multipart/form-data' },
      }).then((res) => {
        const link = res.data.data.link;
        this.img_file[link] = res.data.data.fileId;
        insertImage({ url: link });
      });
    },
    uploadFile() {
      if (!this.isAdminRole && !this.isGroupAdmin) {
        return;
      }
      // 通过ref找到隐藏的input标签，触发它的点击方法
      this.$refs.uploadInput.click();
    },
    // 监听input获取文件的状态
    uploadFileChange(e) {
      // 获取到input选取的文件
      const file = e.target.files[0];
      // 创建form格式的数据，将文件放入form中
      const formdata = new FormData();
      formdata.append('file', file);
      let gid = this.$route.params.groupID;
      if (gid != null && gid != undefined) {
        formdata.append('gid', gid);
      }
      this.$http({
        url: '/api/file/upload-md-file',
        method: 'post',
        data: formdata,
        headers: { 'Content-Type': 'multipart/form-data' },
      }).then((res) => {
        const link = res.data.data.link;
        // 将文件名与文件路径插入当前光标位置
        this.$refs.md.insert(() => ({
          selected: '',
          text: `[${file.name}](${link})`,
        }));
      });
    },
  },
  computed: {
    ...mapGetters(['isAdminRole', 'isGroupAdmin']),
  },
  watch: {
    value(val) {
      if (this.currentValue !== val) {
        this.currentValue = val;
      }
    },
    currentValue(newVal, oldVal) {
      if (newVal !== oldVal) {
        this.$emit('update:value', newVal);
      }
    },
  },
};
</script>
<style>
.mavonEditor {
  width: 100%;
  min-width: 0;
}

.auto-textarea-wrapper .auto-textarea-block {
  white-space: pre-wrap !important;
}
</style>
